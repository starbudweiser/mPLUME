package fr.stephan.mplume

import android.graphics.Path
import java.text.Normalizer

/**
 * Fabrique la police sur la tablette, sans le Mac : tracés → contours → TTF, OTF ou WOFF.
 * 1000 unités par cadratin ; 1 mm du gabarit = 75 unités (hauteur d'x 6 mm = 450, capitales 9 mm = 675).
 */
object FontBuilder {
    const val UPM = 1000
    const val K = 75f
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

    class Font(val family: String, val glyphs: List<Glyph>, val alternates: List<Pair<Int, List<Int>>>)

    // ---------------- Tracé → contours ----------------

    /** Union des formes du stylo (disques aux points, quadrilatères entre eux), puis contours simplifiés, y vers le haut. */
    fun outline(trace: Trace, k: Float = K, weight: Float = 1f): List<Contour> {
        val merged = Path()
        if (!merged.op(shapes(trace, k, weight, 6f), Path(), Path.Op.UNION)) return emptyList()
        return contours(merged)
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

    private fun contours(merged: Path): List<Contour> {
        val pts = merged.approximate(0.6f)
        val raw = mutableListOf<MutableList<Pair<Float, Float>>>()
        var i = 0
        while (i < pts.size) {
            val f = pts[i]; val x = pts[i + 1]; val y = pts[i + 2]
            // Un nouveau contour : même abscisse que le point précédent mais ailleurs. Un segment de longueur nulle
            // (même abscisse, même endroit) n'en est pas un : le prendre pour tel ferme le contour par une corde.
            if (raw.isEmpty() || (i > 0 && f == pts[i - 3] && Math.hypot((x - pts[i - 2]).toDouble(), (y - pts[i - 1]).toDouble()) > 0.05))
                raw += mutableListOf<Pair<Float, Float>>()
            raw.last() += x to y
            i += 3
        }
        val contours = raw.mapNotNull { c ->
            val simple = simplify(c, 1.2f)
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

    /** [harmonize] : tailles des lettres égalisées (voir Harmonize) ; sinon les tracés tels qu'écrits. */
    fun build(store: Store, family: String, harmonize: Boolean = false): Font {
        val glyphs = mutableListOf(notdef())
        val alternates = mutableListOf<Pair<Int, List<Int>>>()
        val byChar = HashMap<String, Glyph>()
        val chars = Tpl.all.map { it.char }.distinct()
        val raw = chars.associateWith { store.pool(it).take(3) }
        val h = if (harmonize) Harmonize.apply(raw) else null
        val pools = h?.pools ?: raw
        val texts = (0 until 8).mapNotNull { store.texts[it] }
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
        return Font(family, glyphs, alternates)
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
