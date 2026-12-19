package fr.stephan.mplume

import java.text.Normalizer

/**
 * Harmonise la taille des lettres sans les déformer : chaque tracé est agrandi ou réduit d'un seul facteur
 * (le même en largeur et en hauteur), autour de la ligne de base. L'épaisseur du trait ne change pas
 * (elle vient de la pression, pas des coordonnées).
 *
 * 1. Familles : hauteur d'x (a c e m n o… et le corps de g j p q y), jambages montants (b d f h k l ß), t,
 *    capitales, chiffres, parenthèses et crochets, ! et ?. Une lettre accentuée suit sa lettre de base.
 * 2. Mesure : point le plus haut du tracé, sans les signes (accent, point du i) ; un signe est un trait
 *    dont le point le plus bas est au-dessus de 60 % de la hauteur de sa famille.
 * 3. Hauteurs visées, ancrées sur les capitales de la personne : hauteur d'x = capitales / 1,5 ;
 *    jambages montants 1,45 à 1,8 hauteur d'x, t 1,2 à 1,5, chiffres 0,8 à 1 capitale (le style de la
 *    personne est gardé dans ces bornes) ; parenthèses, crochets, ! et ? : hauteur des capitales.
 * 4. Facteur = hauteur visée / hauteur mesurée, borné à [1/3, 3] ; jambage descendant au plus 1,5 hauteur d'x.
 *    Un signe prend le facteur moyen de sa famille et garde son écart d'origine au-dessus de la lettre.
 * 5. Enfin tout est mis à l'échelle du gabarit (capitales 9 mm, hauteur d'x 6 mm) : les signes isolés,
 *    la ponctuation et les symboles ne reçoivent que cette mise à l'échelle commune.
 */
object Harmonize {
    private const val XCLASS = "acemnorsuvwxzæœijgpqy"
    private const val ASC = "bdfhklß"
    private const val BRACK = "()[]{}"
    private const val EXCL = "!?"
    private const val CAP_MM = 9f
    private const val CAP_X = 1.5f

    class Result(val pools: Map<String, List<Trace>>, val xMM: Float)

    private fun base(c: String) = Normalizer.normalize(c, Normalizer.Form.NFD).let { String(Character.toChars(it.codePointAt(0))) }

    fun family(c: String): String? {
        val b = base(c); val cp = b.codePointAt(0)
        return when {
            Character.isDigit(cp) -> "dig"
            Character.isUpperCase(cp) || c == "Æ" || c == "Œ" -> "cap"
            b in XCLASS.map { it.toString() } -> "x"
            b in ASC.map { it.toString() } -> "asc"
            b == "t" -> "t"
            c.length == 1 && c in BRACK -> "brack"
            c.length == 1 && c in EXCL -> "excl"
            else -> null
        }
    }

    private fun lo(s: Stroke) = -s.maxY
    private fun hi(s: Stroke) = -s.minY

    /** Point le plus haut, sans les traits entièrement au-dessus de [skip] (mm au-dessus de la ligne de base). */
    private fun top(t: Trace, skip: Float?): Float? =
        t.strokes.filter { skip == null || lo(it) <= skip }.maxOfOrNull { hi(it) }

    private fun median(v: List<Float>) = v.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }

    /** Rend None si l'écriture ne permet pas de mesurer (pas de minuscules ou pas de capitales). */
    fun apply(pools: Map<String, List<Trace>>): Result? {
        // 1er passage : médianes sur les lettres sans accent (ni i ni j, à cause du point).
        val pre = HashMap<String, MutableList<Float>>()
        pools.forEach { (c, ts) ->
            val f = family(c) ?: return@forEach
            if (base(c) != c || c == "i" || c == "j") return@forEach
            ts.forEach { t -> top(t, null)?.let { pre.getOrPut(f) { mutableListOf() } += it } }
        }
        val m0 = pre.mapValues { median(it.value)!! }
        val x0 = m0["x"] ?: return null
        // 2e passage : mesure sans les signes.
        val meas = HashMap<Trace, Float>()
        val fam = HashMap<String, MutableList<Float>>()
        pools.forEach { (c, ts) ->
            val f = family(c) ?: return@forEach
            val skip = 0.6f * (m0[f] ?: x0)
            ts.forEach { t -> top(t, skip)?.let { meas[t] = it; fam.getOrPut(f) { mutableListOf() } += it } }
        }
        val m = fam.mapValues { median(it.value)!! }
        val x = m["x"] ?: return null
        val cap = m["cap"] ?: return null
        if (x < 0.3f || cap < 0.3f) return null
        val xt = cap / CAP_X
        val target = HashMap<String, Float>()
        target["x"] = xt; target["cap"] = cap
        m["asc"]?.let { target["asc"] = xt * (it / x).coerceIn(1.45f, 1.8f) }
        m["t"]?.let { target["t"] = xt * (it / x).coerceIn(1.2f, 1.5f) }
        m["dig"]?.let { target["dig"] = cap * (it / cap).coerceIn(0.8f, 1f) }
        if ("brack" in m) target["brack"] = cap
        if ("excl" in m) target["excl"] = cap
        val g = CAP_MM / cap

        val out = LinkedHashMap<String, List<Trace>>()
        pools.forEach { (c, ts) ->
            val f = family(c)
            out[c] = ts.map { t ->
                val mt = meas[t]
                if (f == null || mt == null || mt < 0.2f) return@map scaled(t, g)
                var k = (target.getValue(f) / mt).coerceIn(1f / 3, 3f)
                if (f == "x") {
                    val depth = t.maxY
                    if (depth > 0.3f) k = minOf(k, 1.5f * xt / depth)
                }
                val skip = 0.6f * (m0[f] ?: x0)
                val km = target.getValue(f) / m.getValue(f)
                Trace(t.strokes.map { s ->
                    if (lo(s) > skip) {
                        // Signe : taille de la famille, même écart au-dessus de la lettre qu'à l'écriture.
                        val cx = (s.minX + s.maxX) / 2; val l = lo(s); val gap = l - mt
                        Stroke(s.p.copyOf().also { p ->
                            for (i in 0 until s.n) {
                                p[i * 5] = ((s.x(i) - cx) * km + cx * k) * g
                                p[i * 5 + 1] = ((s.y(i) + l) * km - (mt * k + gap)) * g
                            }
                        })
                    } else s.moved(0f, k * g, 0f, 0f)
                })
            }
        }
        return Result(out, xt * g)
    }

    // ---------------- Espacement ----------------

    /**
     * Approches gauche et droite (unités de police) d'une lettre harmonisée, d'après le blanc réel et non la boîte :
     * sur 30 lignes horizontales dans la hauteur d'x (minuscules) ou des capitales (capitales, chiffres), on mesure
     * la distance entre le bord de la boîte et l'encre, plafonnée à 35 % de la bande. L'approche est le blanc visé
     * moins ce blanc moyen : une lettre ouverte ou à long trait d'attaque se rapproche, une lettre droite s'écarte.
     * Blanc visé : 11 % de la hauteur d'x pour les minuscules, 12 % de la hauteur des capitales pour les capitales
     * et les chiffres. Les minuscules peuvent se chevaucher (les liaisons cursives se rejoignent), pas les capitales
     * ni les chiffres. Rend null pour les autres signes (approche par défaut).
     */
    fun sides(c: String, cs: List<FontBuilder.Contour>): Pair<Int, Int>? {
        if (cs.isEmpty()) return null
        val f = family(c) ?: return null
        val low = f == "x" || f == "asc" || f == "t"
        if (!low && f != "cap" && f != "dig") return null
        val top = if (low) 450f else 675f
        val target = if (low) 0.11f * 450f else 0.12f * 675f
        val minSide = if (low) -75 else 8
        val dmax = 0.35f * top
        val xMin = cs.minOf { it.x.min() }; val xMax = cs.maxOf { it.x.max() }
        var sumL = 0f; var sumR = 0f; val n = 30
        for (i in 0 until n) {
            val y = top * (0.05f + 0.9f * i / (n - 1))
            var l = Float.MAX_VALUE; var r = -Float.MAX_VALUE
            cs.forEach { k ->
                for (a in 0 until k.n) {
                    val b = (a + 1) % k.n
                    val ya = k.y[a].toFloat(); val yb = k.y[b].toFloat()
                    if ((ya <= y) != (yb <= y)) {
                        val x = k.x[a] + (y - ya) / (yb - ya) * (k.x[b] - k.x[a])
                        if (x < l) l = x; if (x > r) r = x
                    }
                }
            }
            if (l == Float.MAX_VALUE) { sumL += dmax; sumR += dmax }
            else { sumL += minOf(l - xMin, dmax); sumR += minOf(xMax - r, dmax) }
        }
        val lsb = Math.round(target - sumL / n).coerceAtLeast(minSide)
        val rsb = Math.round(target - sumR / n).coerceAtLeast(minSide)
        return lsb to rsb
    }

    private fun scaled(t: Trace, g: Float) = Trace(t.strokes.map { it.moved(0f, g, 0f, 0f) })
}
