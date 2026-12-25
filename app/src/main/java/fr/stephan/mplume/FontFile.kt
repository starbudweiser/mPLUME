package fr.stephan.mplume

import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.util.zip.Deflater

/** Petit tampon big-endian. */
class Bytes {
    private val o = ByteArrayOutputStream()
    val size get() = o.size()
    fun u8(v: Int) = apply { o.write(v and 0xFF) }
    fun u16(v: Int) = apply { o.write(v shr 8 and 0xFF); o.write(v and 0xFF) }
    fun i16(v: Int) = u16(v.coerceIn(-32768, 32767) and 0xFFFF)
    fun u32(v: Long) = apply { for (s in intArrayOf(24, 16, 8, 0)) o.write((v shr s).toInt() and 0xFF) }
    fun i64(v: Long) = apply { for (s in 56 downTo 0 step 8) o.write((v shr s).toInt() and 0xFF) }
    fun bytes(b: ByteArray) = apply { o.write(b) }
    fun pad4() = apply { while (o.size() % 4 != 0) o.write(0) }
    fun toArray(): ByteArray = o.toByteArray()
}

/**
 * Écriture des fichiers de police : TrueType (glyf), OpenType CFF, WOFF 1.0.
 * Porté de FontWriter.swift (mFONTS), avec en plus CFF, WOFF et la fonction calt qui fait tourner les 3 tracés et choisit les liaisons.
 */
object FontFile {
    enum class Format(val ext: String, val mime: String) { TTF("ttf", "font/ttf"), OTF("otf", "font/otf"), WOFF("woff", "font/woff") }

    const val ASC = 950
    const val DESC = -300
    /** Marque d'une police liée, dans son numéro de version : elle ne se lie pas deux fois. */
    const val LINKED = "; liaisons"

    fun write(f: FontBuilder.Font, format: Format): ByteArray = when (format) {
        Format.TTF -> ttf(f)
        Format.OTF -> otf(f)
        Format.WOFF -> woff(ttf(f))
    }

    private class Box(val xMin: Int, val yMin: Int, val xMax: Int, val yMax: Int)

    private fun box(f: FontBuilder.Font): Box {
        val real = f.glyphs.filter { it.contours.isNotEmpty() }
        return Box(real.minOf { it.xMin }, real.minOf { it.yMin }, real.maxOf { it.xMax }, real.maxOf { it.yMax })
    }

    fun ttf(f: FontBuilder.Font): ByteArray {
        val (glyf, loca) = glyfLoca(f)
        val b = box(f)
        return assemble(0x00010000, listOfNotNull(
            gsub(f)?.let { "GSUB" to it }, "OS/2" to os2(f, b), "cmap" to cmap(f), "glyf" to glyf, "head" to head(b, 1), "hhea" to hhea(f, b),
            "hmtx" to hmtx(f), "loca" to loca, "maxp" to maxp(f, true), "name" to name(f), "post" to post(),
        ))
    }

    fun otf(f: FontBuilder.Font): ByteArray {
        val b = box(f)
        return assemble(0x4F54544F, listOfNotNull(
            "CFF " to cff(f, b), gsub(f)?.let { "GSUB" to it }, "OS/2" to os2(f, b), "cmap" to cmap(f), "head" to head(b, 0), "hhea" to hhea(f, b),
            "hmtx" to hmtx(f), "maxp" to maxp(f, false), "name" to name(f), "post" to post(),
        ))
    }

    // ---------------- glyf / loca ----------------

    private fun glyfLoca(f: FontBuilder.Font): Pair<ByteArray, ByteArray> {
        val glyf = Bytes(); val loca = Bytes()
        f.glyphs.forEach { g ->
            loca.u32(glyf.size.toLong())
            if (g.contours.isEmpty()) return@forEach
            glyf.i16(g.contours.size).i16(g.xMin).i16(g.yMin).i16(g.xMax).i16(g.yMax)
            var end = -1
            g.contours.forEach { end += it.n; glyf.u16(end) }
            glyf.u16(0)
            // Points tous sur la courbe ; écarts courts sur un octet et drapeaux répétés, comme le prévoit le format.
            val flags = ArrayList<Int>(); val xs = Bytes(); val ys = Bytes(); var px = 0; var py = 0
            fun put(d: Int, b: Bytes, short: Int, same: Int): Int = when {
                d == 0 -> same
                d in -255..255 -> { b.u8(Math.abs(d)); short or (if (d > 0) same else 0) }
                else -> { b.i16(d); 0 }
            }
            g.contours.forEach { c -> for (i in 0 until c.n) { flags += 1 or put(c.x[i] - px, xs, 2, 16) or put(c.y[i] - py, ys, 4, 32); px = c.x[i]; py = c.y[i] } }
            var i = 0
            while (i < flags.size) {
                var r = 0
                while (r < 255 && i + r + 1 < flags.size && flags[i + r + 1] == flags[i]) r++
                if (r > 1) { glyf.u8(flags[i] or 8).u8(r) } else { r = 0; glyf.u8(flags[i]) }
                i += r + 1
            }
            glyf.bytes(xs.toArray()).bytes(ys.toArray())
            glyf.pad4()
        }
        loca.u32(glyf.size.toLong())
        return glyf.toArray() to loca.toArray()
    }

    // ---------------- CFF ----------------

    private fun cffInt(b: Bytes, v: Int) {
        when (v) {
            in -107..107 -> b.u8(v + 139)
            in 108..1131 -> { val w = v - 108; b.u8(w / 256 + 247).u8(w % 256) }
            in -1131..-108 -> { val w = -v - 108; b.u8(w / 256 + 251).u8(w % 256) }
            in -32768..32767 -> b.u8(28).u16(v and 0xFFFF)
            else -> b.u8(29).u32(v.toLong())
        }
    }

    private fun dictInt5(b: Bytes, v: Int) { b.u8(29).u32(v.toLong()) }

    private fun index(items: List<ByteArray>): ByteArray {
        val b = Bytes()
        b.u16(items.size)
        if (items.isEmpty()) return b.toArray()
        b.u8(4)
        var off = 1L
        b.u32(off); items.forEach { off += it.size; b.u32(off) }
        items.forEach { b.bytes(it) }
        return b.toArray()
    }

    private fun charstring(g: FontBuilder.Glyph): ByteArray {
        val b = Bytes()
        cffInt(b, g.advance)                       // largeur (nominalWidthX = 0)
        var cx = 0; var cy = 0
        // PostScript : contours extérieurs dans le sens trigonométrique, l'inverse de TrueType.
        g.contours.map { it.reversed() }.forEach { c ->
            cffInt(b, c.x[0] - cx); cffInt(b, c.y[0] - cy); b.u8(21)
            cx = c.x[0]; cy = c.y[0]
            var i = 1
            while (i < c.n) {
                val end = minOf(c.n, i + 24)
                for (k in i until end) { cffInt(b, c.x[k] - cx); cffInt(b, c.y[k] - cy); cx = c.x[k]; cy = c.y[k] }
                b.u8(5); i = end
            }
        }
        b.u8(14)
        return b.toArray()
    }

    private fun cff(f: FontBuilder.Font, bb: Box): ByteArray {
        val ps = psName(f.family)
        val names = f.glyphs.drop(1).map { it.name }
        val strings = index(names.map { it.toByteArray(Charsets.US_ASCII) })
        val charset = Bytes().u8(0).apply { names.indices.forEach { u16(391 + it) } }.toArray()
        val charStrings = index(f.glyphs.map { charstring(it) })
        val priv = Bytes().apply { cffInt(this, 0); u8(20); cffInt(this, 0); u8(21) }.toArray()
        val header = byteArrayOf(1, 0, 4, 4)
        val nameIdx = index(listOf(ps.toByteArray(Charsets.US_ASCII)))
        fun top(charsetOff: Int, csOff: Int, privOff: Int): ByteArray = Bytes().apply {
            cffInt(this, bb.xMin); cffInt(this, bb.yMin); cffInt(this, bb.xMax); cffInt(this, bb.yMax); u8(5)
            dictInt5(this, charsetOff); u8(15)
            dictInt5(this, csOff); u8(17)
            dictInt5(this, priv.size); dictInt5(this, privOff); u8(18)
        }.toArray()
        val topLen = index(listOf(top(0, 0, 0))).size
        val gsubrs = index(emptyList())
        val charsetOff = header.size + nameIdx.size + topLen + strings.size + gsubrs.size
        val csOff = charsetOff + charset.size
        val privOff = csOff + charStrings.size
        return Bytes().bytes(header).bytes(nameIdx).bytes(index(listOf(top(charsetOff, csOff, privOff)))).bytes(strings).bytes(gsubrs)
            .bytes(charset).bytes(charStrings).bytes(priv).toArray()
    }

    // ---------------- GSUB : calt fait tourner tracé 1, 2, 3, puis lie les lettres ----------------

    private fun coverage(gids: List<Int>) = Bytes().u16(1).u16(gids.size).apply { gids.forEach { u16(it) } }.toArray()

    private fun single(map: List<Pair<Int, Int>>): ByteArray {
        val sorted = map.sortedBy { it.first }
        val cov = coverage(sorted.map { it.first })
        val head = 6 + 2 * sorted.size
        return Bytes().u16(2).u16(head).u16(sorted.size).apply { sorted.forEach { u16(it.second) } }.bytes(cov).toArray()
    }

    private fun lookup(type: Int, subtables: List<ByteArray>): ByteArray {
        val b = Bytes().u16(type).u16(0).u16(subtables.size)
        var off = 6 + 2 * subtables.size
        subtables.forEach { b.u16(off); off += it.size }
        subtables.forEach { b.bytes(it) }
        return b.toArray()
    }

    /** Chaînage format 3 à zéro ou un glyphe de contexte de chaque côté ; [lookup] null : la règle arrête la recherche sans rien changer. */
    private fun chain(back: Collection<Int>?, input: Collection<Int>, ahead: Collection<Int>?, lookup: Int?): ByteArray {
        val covs = listOf(back, input, ahead).map { c -> c?.let { coverage(it.toSortedSet().toList()) } }
        var off = 2 + 2 + (if (back != null) 2 else 0) + 2 + 2 + 2 + (if (ahead != null) 2 else 0) + 2 + (if (lookup != null) 4 else 0)
        val b = Bytes().u16(3)
        covs.forEachIndexed { i, c -> b.u16(if (c == null) 0 else 1); if (c != null) { b.u16(off); off += c.size } }
        if (lookup == null) b.u16(0) else b.u16(1).u16(0).u16(lookup)
        covs.forEach { if (it != null) b.bytes(it) }
        return b.toArray()
    }

    private fun gsub(f: FontBuilder.Font): ByteArray? {
        val j = f.joins
        if (f.alternates.isEmpty() && j == null) return null
        val lookups = mutableListOf<ByteArray>(); val calts = mutableListOf<Int>()
        if (f.alternates.isNotEmpty()) {
            val alt1 = f.alternates.map { it.first to it.second[0] }
            val alt2 = f.alternates.filter { it.second.size > 1 }.map { it.first to it.second[1] }
            val defaults = f.glyphs.indices.filter { f.glyphs[it].unicode?.let { cp -> Character.isLetterOrDigit(cp) } == true }
            lookups += lookup(1, listOf(single(alt1)))
            if (alt2.isNotEmpty()) lookups += lookup(1, listOf(single(alt2)))
            val subs = mutableListOf<ByteArray>()
            if (alt2.isNotEmpty()) subs += chain(alt1.map { it.second }, alt2.map { it.first }, null, 1)
            subs += chain(defaults, alt1.map { it.first }, null, 0)
            calts += lookups.size; lookups += lookup(6, subs)
        }
        if (j != null) {
            // Liaisons : de gauche à droite, chaque minuscule prend la forme qui convient à la lettre d'avant (déjà traitée) et à celle d'après.
            fun map(m: Map<Int, Int>): Int { lookups += lookup(1, listOf(single(m.toList()))); return lookups.size - 1 }
            val m = j.isol.keys
            fun after(high: Boolean) = m.filter { (it in j.high) == high }.flatMap { listOf(it, j.init.getValue(it), j.medh.getValue(it)) } + (if (high) emptyList() else j.caps.values.toList())
            val low = after(false); val high = after(true)
            val subs = mutableListOf<ByteArray>()
            if (high.isNotEmpty()) { subs += chain(high, m, m, map(j.medh)); subs += chain(high, m, null, map(j.finh)) }
            if (low.isNotEmpty()) { subs += chain(low, m, m, null); subs += chain(low, m, null, map(j.fina)) }
            subs += chain(null, m, m, map(j.init)); subs += chain(null, m, null, map(j.isol))
            if (j.caps.isNotEmpty()) subs += chain(null, j.caps.keys, m, map(j.caps))
            calts += lookups.size; lookups += lookup(6, subs)
        }
        // ScriptList : DFLT et latn, langue par défaut → fonction 0.
        val langSys = Bytes().u16(0).u16(0xFFFF).u16(1).u16(0).toArray()
        val script = Bytes().u16(4).u16(0).bytes(langSys).toArray()
        val scriptList = Bytes().u16(2).apply {
            val o = 2 + 6 * 2
            bytes("DFLT".toByteArray()); u16(o); bytes("latn".toByteArray()); u16(o + script.size)
        }.bytes(script).bytes(script).toArray()
        val feature = Bytes().u16(0).u16(calts.size).apply { calts.forEach { u16(it) } }.toArray()
        val featureList = Bytes().u16(1).bytes("calt".toByteArray()).u16(8).bytes(feature).toArray()
        val lookupList = Bytes().u16(lookups.size).apply {
            var o = 2 + 2 * lookups.size
            lookups.forEach { u16(o); o += it.size }
        }.apply { lookups.forEach { bytes(it) } }.toArray()
        val h = 10
        return Bytes().u32(0x00010000).u16(h).u16(h + scriptList.size).u16(h + scriptList.size + featureList.size)
            .bytes(scriptList).bytes(featureList).bytes(lookupList).toArray()
    }

    // ---------------- tables communes ----------------

    private fun head(b: Box, locFormat: Int): ByteArray {
        val now = System.currentTimeMillis() / 1000 + 2_082_844_800L
        return Bytes().u32(0x00010000).u32(0x00010000).u32(0).u32(0x5F0F3CF5).u16(0x000B).u16(FontBuilder.UPM)
            .i64(now).i64(now).i16(b.xMin).i16(b.yMin).i16(b.xMax).i16(b.yMax).u16(0).u16(8).i16(2).i16(locFormat).i16(0).toArray()
    }

    private fun hhea(f: FontBuilder.Font, b: Box): ByteArray {
        val real = f.glyphs.filter { it.contours.isNotEmpty() }
        return Bytes().u32(0x00010000).i16(ASC).i16(DESC).i16(0).u16(f.glyphs.maxOf { it.advance })
            .i16(real.minOf { it.xMin }).i16(real.minOf { it.advance - it.xMax }).i16(real.maxOf { it.xMax })
            .i16(1).i16(0).i16(0).i16(0).i16(0).i16(0).i16(0).i16(0).u16(f.glyphs.size).toArray()
    }

    private fun hmtx(f: FontBuilder.Font) = Bytes().apply { f.glyphs.forEach { u16(maxOf(0, it.advance)); i16(if (it.contours.isEmpty()) 0 else it.xMin) } }.toArray()

    private fun maxp(f: FontBuilder.Font, tt: Boolean): ByteArray {
        if (!tt) return Bytes().u32(0x00005000).u16(f.glyphs.size).toArray()
        return Bytes().u32(0x00010000).u16(f.glyphs.size).u16(f.glyphs.maxOf { it.points }).u16(f.glyphs.maxOf { it.contours.size })
            .u16(0).u16(0).u16(2).u16(0).u16(0).u16(0).u16(0).u16(0).u16(0).u16(0).u16(0).toArray()
    }

    private fun cmap(f: FontBuilder.Font): ByteArray {
        val map = sortedMapOf<Int, Int>()
        f.glyphs.forEachIndexed { i, g -> g.unicode?.let { if (it !in map) map[it] = i } }
        data class Seg(val start: Int, var end: Int, val delta: Int)
        val segs = mutableListOf<Seg>()
        map.filterKeys { it <= 0xFFFF }.forEach { (u, g) ->
            val d = g - u; val l = segs.lastOrNull()
            if (l != null && l.end + 1 == u && l.delta == d) l.end = u else segs += Seg(u, u, d)
        }
        segs += Seg(0xFFFF, 0xFFFF, 1)
        val n = segs.size
        var sr = 1; var es = 0; while (sr * 2 <= n) { sr *= 2; es++ }
        val f4 = Bytes().u16(4).u16(16 + n * 8).u16(0).u16(n * 2).u16(sr * 2).u16(es).u16(n * 2 - sr * 2)
            .apply { segs.forEach { u16(it.end) }; u16(0); segs.forEach { u16(it.start) }; segs.forEach { u16(it.delta and 0xFFFF) }; segs.forEach { u16(0) } }.toArray()
        val groups = mutableListOf<IntArray>()
        map.forEach { (u, g) -> val l = groups.lastOrNull(); if (l != null && l[1] + 1 == u && l[2] + (u - l[0]) == g) l[1] = u else groups += intArrayOf(u, u, g) }
        val f12 = Bytes().u16(12).u16(0).u32(16L + groups.size * 12).u32(0).u32(groups.size.toLong())
            .apply { groups.forEach { u32(it[0].toLong()); u32(it[1].toLong()); u32(it[2].toLong()) } }.toArray()
        val o4 = 4 + 3 * 8; val o12 = o4 + f4.size
        return Bytes().u16(0).u16(3).u16(0).u16(3).u32(o4.toLong()).u16(0).u16(4).u32(o12.toLong()).u16(3).u16(1).u32(o4.toLong())
            .bytes(f4).bytes(f12).toArray()
    }

    fun psName(family: String): String {
        val latin = Normalizer.normalize(family, Normalizer.Form.NFD).filter { it.code < 128 && it.isLetterOrDigit() }.take(20)
        var h = 2_166_136_261L
        family.toByteArray(Charsets.UTF_8).forEach { h = ((h xor (it.toLong() and 0xFF)) * 16_777_619L) and 0xFFFFFFFFL }
        return (latin.ifEmpty { "MonEcriture" }) + "%06X".format(h and 0xFFFFFF) + "-Regular"
    }

    private fun name(f: FontBuilder.Font): ByteArray {
        val recs = listOf(1 to f.family, 2 to "Regular", 3 to "mPLUME: ${f.family} Regular 1.000", 4 to "${f.family} Regular", 5 to "Version 1.000" + (if (f.joins != null) LINKED else ""), 6 to psName(f.family))
        val strings = Bytes(); val d = Bytes().u16(0).u16(recs.size).u16(6 + recs.size * 12)
        recs.forEach { (id, s) ->
            val b = s.toByteArray(Charsets.UTF_16BE)
            d.u16(3).u16(1).u16(0x0409).u16(id).u16(b.size).u16(strings.size); strings.bytes(b)
        }
        return d.bytes(strings.toArray()).toArray()
    }

    private fun post() = Bytes().u32(0x00030000).u32(0).i16(-100).i16(50).u32(0).u32(0).u32(0).u32(0).u32(0).toArray()

    private fun os2(f: FontBuilder.Font, b: Box): ByteArray {
        val adv = f.glyphs.filter { it.advance > 0 }.map { it.advance }
        val codes = f.glyphs.mapNotNull { it.unicode }.filter { it <= 0xFFFF }
        val d = Bytes().u16(4).i16(adv.sum() / maxOf(1, adv.size)).u16(400).u16(5).u16(0)
        listOf(650, 600, 0, 70, 650, 600, 0, 480, 50, 260).forEach { d.i16(it) }
        d.i16(0).bytes(ByteArray(10)).u32(0x80000007L).u32(0).u32(0).u32(0).bytes("MPLU".toByteArray())
            .u16(0x40 or 0x80).u16(codes.min()).u16(codes.max()).i16(ASC).i16(DESC).i16(0)
            .u16(maxOf(ASC, b.yMax)).u16(maxOf(-DESC, -b.yMin)).u32(1).u32(0).i16(450).i16(675).u16(0).u16(32).u16(if (f.joins != null) 3 else 2)
        return d.toArray()
    }

    // ---------------- assemblage ----------------

    private fun checksum(d: ByteArray, from: Int = 0, len: Int = d.size): Long {
        var sum = 0L; var i = from
        while (i < from + len) {
            var w = 0L
            for (k in 0 until 4) w = (w shl 8) or (if (i + k < from + len) (d[i + k].toLong() and 0xFF) else 0L)
            sum = (sum + w) and 0xFFFFFFFFL; i += 4
        }
        return sum
    }

    private fun assemble(version: Long, tables: List<Pair<String, ByteArray>>): ByteArray {
        val sorted = tables.sortedBy { it.first }; val n = sorted.size
        var sr = 1; var es = 0; while (sr * 2 <= n) { sr *= 2; es++ }
        val d = Bytes().u32(version).u16(n).u16(sr * 16).u16(es).u16(n * 16 - sr * 16)
        var offset = 12 + n * 16; var headOffset = 0
        val body = Bytes()
        sorted.forEach { (tag, t) ->
            d.bytes(tag.toByteArray(Charsets.US_ASCII)).u32(checksum(t)).u32(offset.toLong()).u32(t.size.toLong())
            if (tag == "head") headOffset = offset
            body.bytes(t).pad4(); offset += (t.size + 3) / 4 * 4
        }
        val out = d.bytes(body.toArray()).toArray()
        val adj = (0xB1B0AFBAL - checksum(out)) and 0xFFFFFFFFL
        for (k in 0 until 4) out[headOffset + 8 + k] = (adj shr (24 - 8 * k)).toByte()
        return out
    }

    /** WOFF 1.0 : tables de la police compressées par zlib (une par une). */
    fun woff(sfnt: ByteArray): ByteArray {
        fun u16(o: Int) = (sfnt[o].toInt() and 0xFF shl 8) or (sfnt[o + 1].toInt() and 0xFF)
        fun u32(o: Int) = (u16(o).toLong() shl 16) or u16(o + 2).toLong()
        val n = u16(4)
        class T(val tag: ByteArray, val sum: Long, val data: ByteArray, val comp: ByteArray)
        val ts = (0 until n).map { i ->
            val e = 12 + 16 * i
            val off = u32(e + 8).toInt(); val len = u32(e + 12).toInt()
            val data = sfnt.copyOfRange(off, off + len)
            val z = Deflater(9).run { setInput(data); finish(); val buf = ByteArray(len + 64); val k = deflate(buf); end(); buf.copyOf(k) }
            T(sfnt.copyOfRange(e, e + 4), u32(e + 4), data, if (z.size < data.size) z else data)
        }
        val total = 12 + 16 * n + ts.sumOf { (it.data.size + 3) / 4 * 4 }
        var off = 44 + 20 * n
        val dir = Bytes(); val body = Bytes()
        ts.forEach { t ->
            dir.bytes(t.tag).u32(off.toLong()).u32(t.comp.size.toLong()).u32(t.data.size.toLong()).u32(t.sum)
            body.bytes(t.comp).pad4(); off += (t.comp.size + 3) / 4 * 4
        }
        val length = 44 + 20 * n + body.size
        return Bytes().u32(0x774F4646).u32(u32(0)).u32(length.toLong()).u16(n).u16(0).u32(total.toLong()).u16(1).u16(0)
            .u32(0).u32(0).u32(0).u32(0).u32(0).bytes(dir.toArray()).bytes(body.toArray()).toArray()
    }
}
