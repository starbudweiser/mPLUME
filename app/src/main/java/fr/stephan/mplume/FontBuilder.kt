package fr.stephan.mplume

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import java.text.Normalizer

/**
 * Fabrique la police sur la tablette, sans le Mac : tracés → contours → TTF, OTF ou WOFF.
 * 1000 unités par cadratin ; 1 mm du gabarit = 75 unités (hauteur d'x 6 mm = 450, capitales 9 mm = 675).
 */
object FontBuilder {
    const val UPM = 1000
    const val K = 75f
    private const val PX = 0.4f     // pixels par unité de police pour suivre le bord de l'encre
    const val LSB = 45            // approche par défaut : 0,6 mm de chaque côté

    /** Contour fermé, en unités de police, y vers le haut. */
    class Contour(val x: IntArray, val y: IntArray) {
        val n get() = x.size
        fun area(): Long { var a = 0L; for (i in 0 until n) { val j = (i + 1) % n; a += x[i].toLong() * y[j] - x[j].toLong() * y[i] }; return a }
        fun reversed() = Contour(x.reversedArray(), y.reversedArray())
        fun contains(px: Int, py: Int): Boolean {
            var inside = false; var j = n - 1
            for (i in 0 until n) {
                if ((y[i] > py) != (y[j] > py) && px < (x[j] - x[i]).toDouble() * (py - y[i]) / (y[j] - y[i]) + x[i]) inside = !inside
                j = i
            }
            return inside
        }
        fun shifted(dx: Int, dy: Int) = Contour(IntArray(n) { x[it] + dx }, IntArray(n) { y[it] + dy })
    }

    class Glyph(val name: String, val unicode: Int?, val advance: Int, val contours: List<Contour>) {
        val xMin get() = contours.minOfOrNull { c -> c.x.min() } ?: 0
        val xMax get() = contours.maxOfOrNull { c -> c.x.max() } ?: 0
        val yMin get() = contours.minOfOrNull { c -> c.y.min() } ?: 0
        val yMax get() = contours.maxOfOrNull { c -> c.y.max() } ?: 0
        val points get() = contours.sumOf { it.n }
    }

    /** [joins] : formes de liaison (voir Liaison), null pour une police non liée. */
    class Font(val family: String, val glyphs: List<Glyph>, val alternates: List<Pair<Int, List<Int>>>, val joins: Liaison.Joins? = null)

    // ---------------- Tracé → contours ----------------

    /**
     * Contour de l'encre d'un tracé, en unités de police, y vers le haut : l'encre est dessinée dans une petite image puis
     * son bord est suivi (l'union de formes de Path.op perdait un trait ou tout le tracé une fois sur dix, et prenait plus d'une minute).
     */
    fun outline(trace: Trace, k: Float = K, weight: Float = 1f): List<Contour> {
        if (trace.empty) return emptyList()
        val m = Measure.inkWidth(Measure.NIB * weight, 1f) * k + 4 / PX
        val x0 = trace.minX * k - m; val y0 = trace.minY * k - m
        val px = minOf(PX, 1500f / maxOf((trace.maxX - trace.minX) * k + 2 * m, (trace.maxY - trace.minY) * k + 2 * m))
        val w = Math.ceil((((trace.maxX - trace.minX) * k + 2 * m) * px).toDouble()).toInt() + 1; val h = Math.ceil((((trace.maxY - trace.minY) * k + 2 * m) * px).toDouble()).toInt() + 1
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(px, px); c.translate(-x0, -y0)
        c.drawPath(shapes(trace, k, weight, 2f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -0x1000000 })
        val v = IntArray(w * h); bmp.getPixels(v, 0, w, 0, 0, w, h); bmp.recycle()
        for (i in v.indices) v[i] = v[i] ushr 24
        return contours(trace(v, w, h).map { l -> l.map { (x, y) -> (x + 0.5f) / px + x0 to (y + 0.5f) / px + y0 } }, 1.2f)
    }

    /** Bords d'une image d'opacité (0 à 255), à mi-hauteur : un contour fermé par bord, coordonnées en pixels. */
    private fun trace(v: IntArray, w: Int, h: Int): List<List<Pair<Float, Float>>> {
        // Arête 2(yw + x) : du pixel (x, y) à son voisin de droite ; + 1 : à celui du dessous. next : l'arête suivante du bord.
        val next = HashMap<Int, Int>()
        fun on(x: Int, y: Int) = v[y * w + x] >= 128
        for (y in 0 until h - 1) for (x in 0 until w - 1) {
            val a = on(x, y); val b = on(x + 1, y); val c = on(x + 1, y + 1); val d = on(x, y + 1)
            if (a == b && b == c && c == d) continue
            val t = 2 * (y * w + x); val r = 2 * (y * w + x + 1) + 1; val bt = 2 * ((y + 1) * w + x); val l = t + 1
            if (a == c && b == d) {                      // deux coins opposés : la moyenne dit s'ils se touchent
                val joined = v[y * w + x] + v[y * w + x + 1] + v[(y + 1) * w + x] + v[(y + 1) * w + x + 1] >= 512
                if (a) { next[t] = if (joined) r else l; next[bt] = if (joined) l else r } else { next[r] = if (joined) bt else t; next[l] = if (joined) t else bt }
                continue
            }
            val out = if (a && !b) t else if (b && !c) r else if (c && !d) bt else l
            next[out] = if (!a && b) t else if (!b && c) r else if (!c && d) bt else l
        }
        val loops = ArrayList<List<Pair<Float, Float>>>()
        while (next.isNotEmpty()) {
            val start = next.keys.first(); var e = start; val loop = ArrayList<Pair<Float, Float>>()
            do {
                val i = e / 2; val x = i % w; val y = i / w; val p = v[i]; val q = if (e % 2 == 0) v[i + 1] else v[i + w]
                val f = (127.5f - p) / (q - p)
                loop += if (e % 2 == 0) (x + f) to y.toFloat() else x.toFloat() to (y + f)
                e = next.remove(e) ?: break
            } while (e != start)
            loops += loop
        }
        return loops
    }

    /** L'encre d'un tracé, k unités par mm : disques et quadrilatères de même sens. [step] : écart minimal entre deux points. */
    fun shapes(trace: Trace, k: Float, weight: Float, step: Float): Path {
        val shapes = Path().apply { fillType = Path.FillType.WINDING }
        trace.strokes.forEach { s ->
            var px = Float.NaN; var py = 0f; var pw = 0f
            for (i in 0 until s.n) {
                val x = s.x(i) * k; val y = s.y(i) * k
                val w = Measure.inkWidth(Measure.NIB * weight, s.pr(i)) * k
                if (!px.isNaN() && Math.hypot((x - px).toDouble(), (y - py).toDouble()) < step && i < s.n - 1) continue
                shapes.addCircle(x, y, w / 2, Path.Direction.CW)
                if (!px.isNaN()) quad(shapes, px, py, pw, x, y, w)
                px = x; py = y; pw = w
            }
        }
        return shapes
    }

    /**
     * Contours réunis en un seul tracé sans recouvrement ; les sommets d'origine sont gardés à une demi-unité près.
     * Path.op se trompe parfois : si l'encre change, les contours sont rendus tels quels (superposés, ils se lisent aussi bien).
     */
    fun union(cs: List<Contour>): List<Contour> {
        val p = Path().apply { fillType = Path.FillType.WINDING }
        cs.forEach { c -> p.moveTo(c.x[0].toFloat(), -c.y[0].toFloat()); for (i in 1 until c.n) p.lineTo(c.x[i].toFloat(), -c.y[i].toFloat()); p.close() }
        val merged = Path()
        if (!merged.op(p, Path(), Path.Op.UNION)) return cs
        val raw = mutableListOf<List<Pair<Float, Float>>>(); val pm = PathMeasure(merged, false)
        do {
            val one = Path()
            if (pm.length <= 0f || !pm.getSegment(0f, pm.length, one, true)) continue
            val pts = one.approximate(0.6f)
            raw += (0 until pts.size / 3).map { pts[it * 3 + 1] to pts[it * 3 + 2] }
        } while (pm.nextContour())
        val out = contours(raw, 0.5f)
        val y0 = cs.minOf { it.y.min() }; val y1 = cs.maxOf { it.y.max() }; var a = 0.0; var b = 0.0; var gap = 0.0
        for (k in 0 until 60) {
            val y = y0 + (y1 - y0) * (k + 0.5) / 60; val u = ink(cs, y); val v = ink(out, y)
            a += u; b += v; gap = maxOf(gap, Math.abs(u - v))
        }
        return if (out.isNotEmpty() && Math.abs(a - b) <= 0.005 * a + 2 && gap <= 12) out else cs
    }

    /** Longueur d'encre sur une ligne horizontale (enroulement non nul). */
    private fun ink(cs: List<Contour>, y: Double): Double {
        val ev = ArrayList<Pair<Double, Int>>()
        cs.forEach { c -> for (i in 0 until c.n) { val j = (i + 1) % c.n
            if ((c.y[i] <= y) != (c.y[j] <= y)) ev += (c.x[i] + (y - c.y[i]) / (c.y[j] - c.y[i]) * (c.x[j] - c.x[i])) to (if (c.y[j] > c.y[i]) 1 else -1) } }
        ev.sortBy { it.first }
        var n = 0; var from = 0.0; var sum = 0.0
        ev.forEach { (x, d) -> if (n == 0) from = x; n += d; if (n == 0) sum += x - from }
        return sum
    }

    /** Boucles (y vers le bas) → contours simplifiés, y vers le haut, orientés. */
    private fun contours(raw: List<List<Pair<Float, Float>>>, tol: Float): List<Contour> {
        val contours = raw.mapNotNull { c ->
            val simple = simplify(c, tol)
            val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
            simple.forEach { (x, y) ->
                val ix = Math.round(x); val iy = -Math.round(y)  // y vers le haut
                if (xs.isEmpty() || xs.last() != ix || ys.last() != iy) { xs += ix; ys += iy }
            }
            while (xs.size > 1 && xs.first() == xs.last() && ys.first() == ys.last()) { xs.removeAt(xs.lastIndex); ys.removeAt(ys.lastIndex) }
            if (xs.size < 3) null else Contour(xs.toIntArray(), ys.toIntArray()).takeIf { Math.abs(it.area()) > 8 }
        }
        return orient(contours, outerClockwise = true)
    }

    private fun quad(p: Path, x0: Float, y0: Float, w0: Float, x1: Float, y1: Float, w1: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val len = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 0.01f) return
        val nx = -dy / len; val ny = dx / len
        val a = floatArrayOf(x0 + nx * w0 / 2, y0 + ny * w0 / 2, x1 + nx * w1 / 2, y1 + ny * w1 / 2, x1 - nx * w1 / 2, y1 - ny * w1 / 2, x0 - nx * w0 / 2, y0 - ny * w0 / 2)
        // Même sens que les disques (horaire à l'écran, y vers le bas) : l'union garde tout ce qui est couvert.
        var area = 0f
        for (k in 0 until 4) { val j = (k + 1) % 4; area += a[k * 2] * a[j * 2 + 1] - a[j * 2] * a[k * 2 + 1] }
        val order = if (area > 0) intArrayOf(0, 1, 2, 3) else intArrayOf(3, 2, 1, 0)
        p.moveTo(a[order[0] * 2], a[order[0] * 2 + 1])
        for (k in 1 until 4) p.lineTo(a[order[k] * 2], a[order[k] * 2 + 1])
        p.close()
    }

    /** Douglas-Peucker sur un contour fermé. */
    private fun simplify(pts: List<Pair<Float, Float>>, tol: Float): List<Pair<Float, Float>> {
        if (pts.size < 5) return pts
        val keep = BooleanArray(pts.size); keep[0] = true; keep[pts.size - 1] = true
        // Coupe aussi au point le plus éloigné du premier, pour qu'un contour fermé ne s'effondre pas.
        val far = pts.indices.maxBy { (pts[it].first - pts[0].first).let { d -> d * d } + (pts[it].second - pts[0].second).let { d -> d * d } }
        keep[far] = true
        val stack = ArrayDeque(listOf(0 to far, far to pts.size - 1))
        while (stack.isNotEmpty()) {
            val (a, b) = stack.removeLast()
            if (b <= a + 1) continue
            val (ax, ay) = pts[a]; val (bx, by) = pts[b]
            val dx = bx - ax; val dy = by - ay; val l = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1e-3f)
            var best = -1; var dist = tol
            for (k in a + 1 until b) {
                val d = Math.abs((pts[k].first - ax) * dy - (pts[k].second - ay) * dx) / l
                if (d > dist) { dist = d; best = k }
            }
            if (best >= 0) { keep[best] = true; stack += a to best; stack += best to b }
        }
        return pts.filterIndexed { k, _ -> keep[k] }
    }

    /** Contours extérieurs dans un sens, trous dans l'autre (profondeur d'imbrication paire = extérieur). */
    fun orient(cs: List<Contour>, outerClockwise: Boolean): List<Contour> = cs.mapIndexed { i, c ->
        val depth = cs.indices.count { j -> j != i && cs[j].contains(c.x[0], c.y[0]) }
        val wantCw = (depth % 2 == 0) == outerClockwise
        val cw = c.area() < 0
        if (cw == wantCw) c else c.reversed()
    }

    // ---------------- Jeu de glyphes ----------------

    private val MARKS = mapOf(0x0301 to "´", 0x0300 to "`", 0x0302 to "^", 0x0308 to "¨", 0x0303 to "~", 0x0327 to "¸", 0x030A to "˚")

    /** [harmonize] : tailles des lettres égalisées (voir Harmonize) ; sinon les tracés tels qu'écrits. [link] : lettres liées (voir Liaison). */
    fun build(store: Store, family: String, harmonize: Boolean = false, link: Boolean = false): Font =
        build(family, Tpl.all.map { it.char }.distinct().associateWith { store.pool(it).take(3) }, (0 until 8).mapNotNull { store.texts[it] }, harmonize, link)

    /** [raw] : jusqu'à trois tracés par caractère, dans l'ordre du gabarit ; [texts] : les phrases écrites. */
    fun build(family: String, raw: Map<String, List<Trace>>, texts: List<TextEntry>, harmonize: Boolean, link: Boolean): Font {
        val glyphs = mutableListOf(notdef())
        val alternates = mutableListOf<Pair<Int, List<Int>>>()
        val byChar = HashMap<String, Glyph>()
        val chars = raw.keys
        val h = if (harmonize) Harmonize.apply(raw) else null
        val pools = h?.pools ?: raw
        val gaps = texts.flatMap { Measure.wordGaps(it) }.sorted()
        val gap = gaps.getOrNull(gaps.size / 2)
        // Harmonisé : l'espace garde son rapport à la taille de l'écriture des phrases (hauteur des traits),
        // ramené à la hauteur d'x de la police (450) ; les approches harmonisées étant serrées, il n'en retire rien.
        val textH = if (h != null) Measure.strokeHeight(texts.flatMap { it.strokes }) else null
        val space = if (h != null) (if (gap != null && textH != null) Math.round(gap / textH * 450f) else 300).coerceIn(200, 500)
            else gap?.let { Math.round(it * K) - 2 * LSB }?.coerceIn(150, 500) ?: 260
        glyphs += Glyph("space", 0x20, space, emptyList())
        glyphs += Glyph("uni00A0", 0xA0, space, emptyList())
        chars.forEach { c ->
            val pool = pools[c].orEmpty()
            if (pool.isEmpty()) return@forEach
            val cp = c.codePointAt(0)
            val outlines = pool.map { outline(it) }.filter { it.isNotEmpty() }
            if (outlines.isEmpty()) return@forEach
            fun sides(o: List<Contour>) = if (h != null) Harmonize.sides(c, o) else null
            val main = place(name(cp), cp, outlines[0], sides(outlines[0]))
            byChar[c] = main
            val gid = glyphs.size; glyphs += main
            val alts = outlines.drop(1).mapIndexed { k, o -> glyphs.size.also { glyphs += place(name(cp) + ".alt${k + 1}", null, o, sides(o)) } }
            if (alts.isNotEmpty() && Character.isLetterOrDigit(cp)) alternates += gid to alts
        }
        // Lettres accentuées absentes : lettre de base + accent écrit seul (abaissé sur une minuscule).
        val have = byChar.keys.toMutableSet()
        for (cp in 0xC0..0x17F) {
            val c = String(Character.toChars(cp))
            if (c in have || !Character.isLetter(cp)) continue
            val d = Normalizer.normalize(c, Normalizer.Form.NFD)
            if (d.codePointCount(0, d.length) != 2) continue
            val base = byChar[String(Character.toChars(d.codePointAt(0)))] ?: continue
            val mark = byChar[MARKS[d.codePointBefore(d.length)] ?: continue] ?: continue
            val cedilla = d.codePointBefore(d.length) == 0x0327
            val mx = (mark.xMin + mark.xMax) / 2; val bx = (base.xMin + base.xMax) / 2
            // Accent posé juste au-dessus de la lettre, cédille juste sous la ligne de base, quel que soit l'endroit où le signe a été écrit.
            val dy = if (cedilla) -20 - mark.yMax else base.yMax + 60 - mark.yMin
            val mc = mark.contours.map { it.shifted(bx - mx, dy) }
            val all = base.contours + mc
            val g = Glyph(name(cp), cp, base.advance, all)
            glyphs += g; have += c
        }
        // Les liaisons viennent en dernier : tailles et épaisseurs sont alors définitives.
        val font = Font(family, glyphs, alternates)
        return (if (link) Liaison.link(font) else null) ?: font
    }

    /** Place l'encre : approche à gauche, chasse = largeur + deux approches (par défaut LSB de chaque côté). */
    private fun place(name: String, cp: Int?, cs: List<Contour>, sides: Pair<Int, Int>? = null): Glyph {
        val xMin = cs.minOf { it.x.min() }; val xMax = cs.maxOf { it.x.max() }
        val (l, r) = sides ?: (LSB to LSB)
        return Glyph(name, cp, maxOf(1, xMax - xMin + l + r), cs.map { it.shifted(l - xMin, 0) })
    }

    private fun name(cp: Int) = if (cp in 0x21..0x7E && Character.isLetterOrDigit(cp)) String(Character.toChars(cp)) else "uni%04X".format(cp)

    fun notdef(): Glyph {
        val w = 500; val t = 50; val h = 675
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int) = Contour(intArrayOf(x0, x0, x1, x1), intArrayOf(y0, y1, y1, y0))
        return Glyph(".notdef", null, w, listOf(rect(t, 0, w - t, h), rect(2 * t, t, w - 2 * t, h - t).reversed()))
    }
}
