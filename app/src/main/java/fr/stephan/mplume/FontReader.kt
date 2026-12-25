package fr.stephan.mplume

/**
 * Lit une police manuscrite déjà faite par mPLUME ou mFONTS (TTF ou OTF) : contours, chasses, caractères, seconds et
 * troisièmes tracés de la fonction calt. Rend une police prête à lier, ramenée à 1000 unités ; l'original n'est jamais modifié.
 */
class FontReader(private val d: ByteArray) {
    class Bad(val linked: Boolean = false) : Exception()

    private fun u8(o: Int) = d[o].toInt() and 0xFF
    private fun u16(o: Int) = u8(o) shl 8 or u8(o + 1)
    private fun i16(o: Int) = u16(o).toShort().toInt()
    private fun u32(o: Int) = (u16(o).toLong() shl 16 or u16(o + 2).toLong()).also { if (it > d.size) throw Bad() }.toInt()
    private val tables = HashMap<String, Pair<Int, Int>>()
    private var scale = 1.0
    private fun sc(v: Double) = Math.round(v * scale).toInt()

    fun read(): FontBuilder.Font = try { parse() } catch (e: IndexOutOfBoundsException) { throw Bad() } catch (e: NegativeArraySizeException) { throw Bad() }

    private fun parse(): FontBuilder.Font {
        if (d.size < 12 || d.size > 24 shl 20) throw Bad()
        for (i in 0 until u16(4)) { val e = 12 + 16 * i; tables[String(d, e, 4, Charsets.ISO_8859_1)] = u32(e + 8) to u32(e + 12) }
        fun t(n: String) = tables[n]?.first ?: throw Bad()
        val upm = u16(t("head") + 18); if (upm !in 16..16384) throw Bad()
        scale = 1000.0 / upm
        val n = u16(t("maxp") + 4); if (n < 2 || n > 8000) throw Bad()
        if (names(5)?.contains(FontFile.LINKED) == true) throw Bad(linked = true)
        val outlines: List<List<FontBuilder.Contour>> = if ("glyf" in tables) glyf(n) else if ("CFF " in tables) Cff().glyphs(n) else throw Bad()
        val nm = u16(t("hhea") + 34).coerceIn(1, n); val hm = t("hmtx")
        val map = cmap()
        val taken = HashSet<Int>(); val byGid = HashMap<Int, Int>(); map.toSortedMap().forEach { (u, g) -> if (g in 1 until n && g !in byGid) byGid[g] = u }
        val glyphs = (0 until n).map { g -> FontBuilder.Glyph(if (g == 0) ".notdef" else "g%04d".format(g), byGid[g], sc(u16(hm + 4 * minOf(g, nm - 1)).toDouble()), outlines[g]) }.toMutableList()
        // Un glyphe pour deux caractères (espace et espace insécable) : une copie par caractère en plus.
        map.toSortedMap().forEach { (u, g) -> if (g in 1 until n && byGid[g] != u && taken.add(u)) glyphs += FontBuilder.Glyph("u%05X".format(u), u, glyphs[g].advance, glyphs[g].contours) }
        return FontBuilder.Font(names(1) ?: "mPLUME", glyphs, alternates(byGid.keys, n))
    }

    private fun names(id: Int): String? {
        val o = tables["name"]?.first ?: return null; val str = o + u16(o + 4)
        for (i in 0 until u16(o + 2)) {
            val r = o + 6 + 12 * i
            if (u16(r) == 3 && u16(r + 6) == id) return String(d, str + u16(r + 10), u16(r + 8), Charsets.UTF_16BE)
        }
        return null
    }

    private fun cmap(): Map<Int, Int> {
        val o = tables["cmap"]?.first ?: throw Bad(); val out = HashMap<Int, Int>()
        for (i in 0 until u16(o + 2)) {
            val s = o + u32(o + 4 + 8 * i + 4)
            when (u16(s)) {
                4 -> {
                    val n = u16(s + 6) / 2
                    for (k in 0 until n) {
                        val end = u16(s + 14 + 2 * k); val start = u16(s + 16 + 2 * n + 2 * k); val delta = u16(s + 16 + 4 * n + 2 * k); val ro = s + 16 + 6 * n + 2 * k; val r = u16(ro)
                        for (c in start..end) {
                            if (c == 0xFFFF) continue
                            val g = if (r == 0) (c + delta) and 0xFFFF else u16(ro + r + 2 * (c - start)).let { if (it == 0) 0 else (it + delta) and 0xFFFF }
                            if (g != 0) out[c] = g
                        }
                    }
                }
                12 -> for (k in 0 until u32(s + 12)) {
                    val g = s + 16 + 12 * k; val a = u32(g); val b = u32(g + 4)
                    if (b - a > 70_000) throw Bad()
                    for (c in a..b) if (c <= 0x10FFFF) out[c] = u32(g + 8) + c - a
                }
            }
        }
        return out
    }

    private fun contour(p: List<Pair<Double, Double>>): FontBuilder.Contour? {
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        p.forEach { (x, y) -> val ix = sc(x); val iy = sc(y); if (xs.isEmpty() || xs.last() != ix || ys.last() != iy) { xs += ix; ys += iy } }
        while (xs.size > 1 && xs.first() == xs.last() && ys.first() == ys.last()) { xs.removeAt(xs.lastIndex); ys.removeAt(ys.lastIndex) }
        return if (xs.size < 3) null else FontBuilder.Contour(xs.toIntArray(), ys.toIntArray())
    }

    private fun glyf(n: Int): List<List<FontBuilder.Contour>> {
        val g = tables.getValue("glyf").first; val l = tables["loca"]?.first ?: throw Bad(); val long = u16(tables.getValue("head").first + 50) == 1
        fun off(i: Int) = if (long) u32(l + 4 * i) else 2 * u16(l + 2 * i)
        return (0 until n).map { i ->
            if (off(i + 1) <= off(i)) return@map emptyList()
            var o = g + off(i); val nc = i16(o)
            if (nc < 0) return@map emptyList()                      // glyphe composé : ni mPLUME ni mFONTS n'en écrivent
            o += 10
            val ends = IntArray(nc) { u16(o + 2 * it) }; o += 2 * nc; o += 2 + u16(o)
            val np = (ends.lastOrNull() ?: -1) + 1; val fl = IntArray(np); var k = 0
            while (k < np) { val f = u8(o++); fl[k++] = f; if (f and 8 != 0) { var r = u8(o++); while (r-- > 0 && k < np) fl[k++] = f } }
            fun coords(short: Int, same: Int): IntArray { var v = 0; return IntArray(np) { val f = fl[it]
                if (f and short != 0) { val b = u8(o++); v += if (f and same != 0) b else -b } else if (f and same == 0) { v += i16(o); o += 2 }; v } }
            val x = coords(2, 16); val y = coords(4, 32); var from = 0
            ends.toList().mapNotNull { e -> val c = quad((from..e).map { Triple(x[it].toDouble(), y[it].toDouble(), fl[it] and 1 != 0) }); from = e + 1; contour(c) }
        }
    }

    /** Contour TrueType (points hors courbe compris) aplati. */
    private fun quad(p: List<Triple<Double, Double, Boolean>>): List<Pair<Double, Double>> {
        if (p.size < 3) return emptyList()
        val q = ArrayList<Triple<Double, Double, Boolean>>()
        p.indices.forEach { i -> val a = p[i]; val b = p[(i + 1) % p.size]; q += a; if (!a.third && !b.third) q += Triple((a.first + b.first) / 2, (a.second + b.second) / 2, true) }
        val s = q.indexOfFirst { it.third }.coerceAtLeast(0); val r = q.drop(s) + q.take(s) + q[s]; val out = ArrayList<Pair<Double, Double>>(); var i = 0
        while (i < r.size) {
            if (r[i].third || i == 0 || i == r.size - 1) { out += r[i].first to r[i].second; i++; continue }
            val a = out.last(); val c = r[i]; val e = r[i + 1]
            for (k in 1..5) { val t = k / 5.0; val u = 1 - t; out += (u * u * a.first + 2 * u * t * c.first + t * t * e.first) to (u * u * a.second + 2 * u * t * c.second + t * t * e.second) }
            i += 2
        }
        return out
    }

    /** Autres tracés d'une lettre : substitutions simples depuis un glyphe qui a un caractère (hors formes de liaison des anciennes versions de mFONTS). */
    private fun alternates(main: Set<Int>, n: Int): List<Pair<Int, List<Int>>> {
        val g = tables["GSUB"]?.first ?: return emptyList(); val ll = g + u16(g + 8); val singles = ArrayList<Map<Int, Int>>(); var joined = false
        fun cover(o: Int): List<Int> = if (u16(o) == 1) (0 until u16(o + 2)).map { u16(o + 4 + 2 * it) }
            else (0 until u16(o + 2)).flatMap { val r = o + 4 + 6 * it; (u16(r)..u16(r + 2)).toList() }
        for (i in 0 until u16(ll)) {
            val l = ll + u16(ll + 2 + 2 * i)
            for (k in 0 until u16(l + 4)) {
                val s = l + u16(l + 6 + 2 * k)
                when (u16(l)) {
                    1 -> cover(s + u16(s + 2)).let { c -> singles += if (u16(s) == 1) c.associateWith { (it + u16(s + 4)) and 0xFFFF } else c.withIndex().associate { (j, v) -> v to u16(s + 6 + 2 * j) } }
                    6 -> if (u16(s) == 3) { var o = s + 2; o += 2 + 2 * u16(o); o += 2 + 2 * u16(o); if (u16(o) > 0) joined = true }
                }
            }
        }
        val use = if (joined) singles.dropLast(3) else singles
        val out = LinkedHashMap<Int, MutableList<Int>>()
        use.forEach { m -> m.forEach { (a, b) -> if (a in main && b in 1 until n && b !in main) out.getOrPut(a) { mutableListOf() } += b } }
        return out.map { it.key to it.value.distinct().take(2) }
    }

    /** Contours PostScript (CFF) : les opérateurs qu'écrivent les deux applis (rmoveto, rlineto, rrcurveto…). */
    private inner class Cff {
        private val o = tables.getValue("CFF ").first
        private fun index(p: Int): Pair<List<Pair<Int, Int>>, Int> {
            val n = u16(p); if (n == 0) return emptyList<Pair<Int, Int>>() to p + 2
            val os = u8(p + 2); fun off(i: Int): Int { var v = 0; for (k in 0 until os) v = v shl 8 or u8(p + 3 + i * os + k); return v }
            val base = p + 3 + (n + 1) * os - 1
            return (0 until n).map { base + off(it) to base + off(it + 1) } to base + off(n)
        }
        fun glyphs(n: Int): List<List<FontBuilder.Contour>> {
            val (_, p1) = index(o + u8(o + 2)); val (top, _) = index(p1); var i = top[0].first; val st = ArrayList<Int>(); var cs = 0
            while (i < top[0].second) {
                val b = u8(i)
                when {
                    b == 28 -> { st += i16(i + 1); i += 3 }
                    b == 29 -> { st += (u16(i + 1) shl 16) or u16(i + 3); i += 5 }
                    b == 30 -> { i++; while (u8(i) and 15 != 15 && u8(i) shr 4 != 15) i++; i++; st += 0 }
                    b >= 32 -> { val (v, l) = num(i); st += v.toInt(); i += l }
                    else -> { if (b == 12) i++ else if (b == 17) cs = st.last(); st.clear(); i++ }
                }
            }
            if (cs == 0) throw Bad()
            val (chars, _) = index(o + cs)
            return (0 until n).map { chars.getOrNull(it)?.let { (a, b) -> run(a, b) } ?: emptyList() }
        }
        private fun num(i: Int): Pair<Double, Int> { val b = u8(i); return when {
            b == 28 -> i16(i + 1).toDouble() to 3
            b <= 246 -> (b - 139).toDouble() to 1
            b <= 250 -> ((b - 247) * 256 + u8(i + 1) + 108).toDouble() to 2
            b <= 254 -> (-(b - 251) * 256 - u8(i + 1) - 108).toDouble() to 2
            else -> (((u16(i + 1) shl 16) or u16(i + 3)) / 65536.0) to 5
        } }
        private fun run(a: Int, b: Int): List<FontBuilder.Contour> {
            var i = a; val st = ArrayList<Double>(); val out = ArrayList<FontBuilder.Contour>(); var cur = ArrayList<Pair<Double, Double>>(); var x = 0.0; var y = 0.0
            fun close() { contour(cur)?.let { out += it.reversed() }; cur = ArrayList() }
            fun move(dx: Double, dy: Double) { close(); x += dx; y += dy; cur += x to y }
            fun line(dx: Double, dy: Double) { x += dx; y += dy; cur += x to y }
            fun curve(v: List<Double>) {
                val x0 = x; val y0 = y; val x1 = x0 + v[0]; val y1 = y0 + v[1]; val x2 = x1 + v[2]; val y2 = y1 + v[3]; x = x2 + v[4]; y = y2 + v[5]
                for (k in 1..8) { val t = k / 8.0; val u = 1 - t
                    cur += (u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x) to (u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y) }
            }
            while (i < b) {
                val op = u8(i)
                if (op == 28 || op >= 32) { val (v, l) = num(i); st += v; i += l; continue }
                when (op) {
                    21 -> move(st[st.size - 2], st[st.size - 1])
                    22 -> move(st.last(), 0.0)
                    4 -> move(0.0, st.last())
                    5 -> for (k in 0 until st.size / 2) line(st[2 * k], st[2 * k + 1])
                    6, 7 -> st.forEachIndexed { k, v -> if ((k % 2 == 0) == (op == 6)) line(v, 0.0) else line(0.0, v) }
                    8 -> for (k in 0 until st.size / 6) curve(st.subList(6 * k, 6 * k + 6))
                    14 -> { close(); return out }
                    else -> throw Bad()
                }
                st.clear(); i++
            }
            close(); return out
        }
    }
}
