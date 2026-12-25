package fr.stephan.mplume

import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Moteur de liaisons : crée ou prolonge les traits d'attaque et de sortie des minuscules pour que les mots s'écrivent
 * d'un seul trait. Il passe après l'harmonisation (les lettres se rejoignent à une hauteur commune, qui n'a de sens
 * qu'à la même échelle) et ne lit que les contours : il lie aussi une police déjà faite, sans les tracés.
 *
 * 1. Bouts de trait : là où le contour fait demi-tour sur une largeur de plume. De chaque bout, l'axe et l'épaisseur
 *    du trait sont suivis jusqu'à la lettre.
 * 2. Mesures communes : épaisseur, hauteur et pente du raccord bas (sorties de a, c, e, n…), hauteur du raccord haut
 *    (bras de o, v, w, b).
 * 3. Chaque lettre reçoit une sortie (basse ou haute) et deux attaques (après une sortie basse, après une haute).
 *    Le trait réel est coupé au raccord ou prolongé jusqu'à lui ; s'il manque, il est créé. Le reste ne change pas.
 * 4. La police choisit la forme d'après les voisines (fonction calt) ; en début et en fin de mot, et pour une lettre
 *    seule, le tracé de la personne est gardé.
 *
 * Prototype, critères et mesures : dev/tools/liaisons, dev/docs/liaisons.md. Même calcul dans mFONTS (Liaison.swift).
 */
object Liaison {
    /** Formes ajoutées à la police (indices de glyphes) : clé = forme reliée des deux côtés, celle du caractère. */
    class Joins(
        val init: Map<Int, Int>, val fina: Map<Int, Int>, val isol: Map<Int, Int>,
        val medh: Map<Int, Int>, val finh: Map<Int, Int>, val caps: Map<Int, Int>, val high: Set<Int>,
    )

    class V(val x: Double, val y: Double)

    /** Contour fermé, encre à droite du sens de parcours. */
    private class Poly(val p: List<V>) {
        val s = DoubleArray(p.size + 1).also { for (i in p.indices) { val b = p[(i + 1) % p.size]; it[i + 1] = it[i] + hypot(b.x - p[i].x, b.y - p[i].y) } }
        val len get() = s[p.size]
        val area = p.indices.sumOf { val b = p[(it + 1) % p.size]; p[it].x * b.y - b.x * p[it].y } / 2
        val minY = p.minOf { it.y }
        fun at(t0: Double): V {
            val t = mod(t0, len)
            var lo = 0; var hi = p.size - 1
            while (lo < hi) { val m = (lo + hi + 1) / 2; if (s[m] <= t) lo = m else hi = m - 1 }
            val a = p[lo]; val b = p[(lo + 1) % p.size]; val f = (t - s[lo]) / max(1e-9, s[lo + 1] - s[lo])
            return V(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
        }
    }

    /** Bout de trait libre, de l'extrémité (indice 0) vers la lettre : axe m, épaisseur w, bords a et b (abscisses), distance d. */
    private class Tip(val poly: Poly, val li: Int, val end: V, val s: Double) {
        val m = ArrayList<V>(); val w = ArrayList<Double>(); val a = ArrayList<Double>(); val b = ArrayList<Double>(); val d = ArrayList<Double>()
        var out = V(0.0, 0.0); var pt = end
        val n get() = m.size - 1
        fun dir(i: Int): V { val k = min(n, i + 2); val j = max(0, i - 2); return norm(m[k].x - m[j].x, m[k].y - m[j].y) }
        fun nearest(dist: Double) = m.indices.minBy { abs(d[it] - dist) }
        fun pop() { listOf(w, a, b, d).forEach { it.removeAt(it.lastIndex) }; m.removeAt(m.lastIndex) }
    }

    private class Node(val p: V, val d: V, val w: Double)
    /** Coupe du contour entre les abscisses a et b, remplacée par un trait ou par le flanc `mid`. */
    private class Cut(val li: Int, val a: Double, val b: Double, val ribbon: List<Node>?, val mid: List<V> = emptyList())
    private class Join(val x: Double, val cut: Cut? = null, val add: List<Node>? = null)
    private class Letter(val c: String, val cs: List<Poly>, val body: List<Poly>, val x0: Double, val x1: Double, val tips: List<Tip>) {
        var entry: Tip? = null; var up: Tip? = null; var exit: Tip? = null
    }

    /** Mesures communes : hauteur d'x, épaisseur, raccord bas (hauteur, angle), raccord haut ; part des lettres à sortie et à attaque. */
    class Style(val x: Double) {
        var w = 0.0; var low = 0.0; var angle = 0.0; var high = 0.0
        var exits = 0.0; var entries = 0.0
        /** Écriture liée : la plupart des lettres ont un trait de sortie, et une bonne part un trait d'attaque. */
        val cursive get() = exits >= 0.6 && entries >= 0.4
    }

    private const val HIGH_ANGLE = -4.0
    private fun mod(a: Double, b: Double): Double { val r = a % b; return if (r < 0) r + b else r }
    private fun norm(x: Double, y: Double): V { val l = hypot(x, y).coerceAtLeast(1e-9); return V(x / l, y / l) }
    private fun neg(v: V) = V(-v.x, -v.y)
    private fun rad(a: Double) = a * PI / 180
    private fun deg(a: Double) = V(cos(rad(a)), sin(rad(a)))
    private fun angleOf(v: V) = atan2(v.y, v.x) * 180 / PI
    private fun median(v: List<Double>) = v.sorted()[v.size / 2]
    private fun base(c: String) = Normalizer.normalize(c, Normalizer.Form.NFD).let { String(Character.toChars(it.codePointAt(0))) }

    /** Intervalles d'encre sur une ligne horizontale (enroulement non nul). */
    private fun runs(cs: List<Poly>, y: Double): List<V> {
        val ev = ArrayList<Pair<Double, Int>>()
        cs.forEach { c ->
            for (i in c.p.indices) {
                val a = c.p[i]; val b = c.p[(i + 1) % c.p.size]
                if ((a.y <= y) != (b.y <= y)) ev += (a.x + (y - a.y) / (b.y - a.y) * (b.x - a.x)) to (if (b.y > a.y) 1 else -1)
            }
        }
        ev.sortWith(compareBy({ it.first }, { it.second }))
        val out = ArrayList<V>(); var n = 0; var from = 0.0
        ev.forEach { (x, s) -> if (n == 0) from = x; n += s; if (n == 0) out += V(from, x) }
        return out
    }

    // ---------------- bouts de trait ----------------

    private fun tips(c: Poly, li: Int, w: Double): List<Tip> {
        if (c.len < 5 * w) return emptyList()
        val st = w * 0.1; val n = (c.len / st).toInt(); val r = 1.15 * w; val q = 0.45 * w
        val hit = arrayOfNulls<Double>(n)
        for (i in 0 until n) {
            val s = i * st; val a = c.at(s - r); val b = c.at(s + r); val a0 = c.at(s - r - q); val b0 = c.at(s + r + q)
            val da = norm(a.x - a0.x, a.y - a0.y); val db = norm(b0.x - b.x, b0.y - b.y); val ch = hypot(b.x - a.x, b.y - a.y)
            if (da.x * db.x + da.y * db.y > -0.72 || ch <= 0.4 * w || ch >= 1.5 * w) continue
            if (da.x * (b.y - a.y) - da.y * (b.x - a.x) >= 0) continue          // l'encre est à droite
            val o = norm(da.x - db.x, da.y - db.y); val p = c.at(s)
            hit[i] = (p.x - (a.x + b.x) / 2) * o.x + (p.y - (a.y + b.y) / 2) * o.y
        }
        val start = hit.indexOfFirst { it == null }.coerceAtLeast(0)
        val out = ArrayList<Tip>(); val grp = ArrayList<Int>()
        for (k in 0..n) {
            val i = (start + k) % n
            if (hit[i] != null) { grp += i; continue }
            if (grp.isNotEmpty()) { trace(c, li, grp.maxBy { hit[it]!! } * st, w)?.let { out += it }; grp.clear() }
        }
        return out
    }

    /** Bouts cherchés à trois échelles : un bout effilé ou écrasé échappe à une seule. */
    private fun allTips(c: Poly, li: Int, w: Double): List<Tip> {
        val out = ArrayList<Tip>()
        for (k in doubleArrayOf(1.0, 1.15, 0.87)) tips(c, li, w * k).forEach { t ->
            val near = out.indexOfFirst { min(mod(t.s - it.s, c.len), mod(it.s - t.s, c.len)) <= 1.5 * w }
            if (near < 0) out += t else if (t.d.last() > 1.5 * out[near].d.last() + w) out[near] = t      // le même bout, mieux suivi
        }
        return out
    }

    private val STEPS = arrayOf(1.0 to 1.0, 1.5 to 0.5, 0.5 to 1.5, 2.0 to 0.0, 0.0 to 2.0)

    /** Suit le trait depuis son bout : les deux bords avancent ensemble, au plus près l'un de l'autre, jusqu'à ce que le trait s'élargisse. */
    private fun trace(c: Poly, li: Int, s: Double, w: Double): Tip? {
        val t = Tip(c, li, c.at(s), s); var sa = s - 0.8 * w; var sb = s + 0.8 * w; val st = w * 0.1; var d = 0.0; var w0 = w
        while (c.len - (sb - sa) > 2 * w && d < 12 * w) {
            val a = c.at(sa); val b = c.at(sb); val ch = hypot(b.x - a.x, b.y - a.y); val m = V((a.x + b.x) / 2, (a.y + b.y) / 2)
            if (t.w.size > 6) w0 = max(w, median(t.w.take(20)))
            if (ch > 1.4 * w0) break
            t.m.lastOrNull()?.let { d += hypot(m.x - it.x, m.y - it.y) }
            t.m += m; t.w += ch; t.a += sa; t.b += sb; t.d += d
            val k = STEPS.minBy { (da, db) ->
                val p = c.at(sa - da * st); val q = c.at(sb + db * st)
                hypot(p.x - q.x, p.y - q.y) + 0.15 * st * abs(da - db)
            }
            sa -= k.first * st; sb += k.second * st
        }
        if (t.w.isEmpty()) return null
        w0 = max(w, median(t.w.take(20)))
        while (t.w.size > 1 && t.w.last() > 1.25 * w0) t.pop()
        if (t.d.last() < 0.3 * w) return null
        val k = min(t.n, 5)
        t.out = norm(t.m[0].x - t.m[k].x, t.m[0].y - t.m[k].y)
        t.pt = V(t.end.x - t.out.x * t.w[0] / 2, t.end.y - t.out.y * t.w[0] / 2)
        return t
    }

    // ---------------- lecture d'une lettre ----------------

    private fun analyse(cs: List<Poly>, x: Double, w: Double, c: String): Letter? {
        val idx = cs.indices.filter { cs[it].minY < 0.95 * x }; val body = idx.map { cs[it] }
        val band = (0 until 24).flatMap { runs(body, x * (-0.1 + 1.12 * it / 23)) }
        if (band.isEmpty()) return null
        val ts = idx.filter { cs[it].area < 0 }.flatMap { allTips(cs[it], it, w) }
        val g = Letter(c, cs, body, band.minOf { it.x }, band.maxOf { it.y }, ts)
        fun attack(t: Tip): Boolean {
            if (t.pt.y <= -0.3 * x || t.pt.y >= 1.1 * x) return false
            val q = t.m[t.nearest(0.35 * x)]; val c0 = norm(t.pt.x - q.x, t.pt.y - q.y)      // direction d'ensemble du départ, sans son petit crochet
            if (t.pt.y < 0.3 * x && c0.x < -0.55 && c0.y > -0.85 && c0.y < 0.5 && t.pt.x < g.x0 + 0.15 * x) return true
            if (t.out.y < -0.6 && t.pt.y > 0.25 * x) return t.pt.x < g.x0 + 0.15 * x      // crochet de m, n, v… : le bout pointe vers le bas
            return t.out.x < -0.2 && t.out.y > -0.85 && t.out.y < 0.45 && t.pt.x < g.x0 + 0.45 * x
        }
        // Rien à gauche du trait : la barre d'un e qui dépasse un peu de la panse n'est pas une attaque.
        fun outside(t: Tip) = t.m.indices.none { i ->
            t.d[i] > 0.08 * x && t.d[i] < 0.35 * x && runs(body, t.m[i].y).any { it.y < min(t.pt.x, t.m[i].x) - 0.3 * w }
        }
        g.entry = ts.filter { attack(it) && outside(it) }.minByOrNull { it.pt.x + 0.4 * it.pt.y }
        if (g.entry == null) g.up = ts.filter { it.out.y > 0.75 && it.pt.y > 0.65 * x && it.pt.y < 1.2 * x && it.pt.x < g.x0 + 0.35 * x }.minByOrNull { it.pt.x }
        g.exit = ts.filter { t ->
            t !== g.entry && t.pt.y > -0.55 * x && t.pt.y < 1.12 * x && t.pt.x >= g.x1 - 0.25 * x &&
                !(t.pt.y > 0.6 * x && t.out.y < -0.1) &&                             // retombée du haut d'un c ou d'un s
                (t.out.x > 0.35 && t.out.y > -0.4 || t.out.y > 0.6 && t.pt.y < 0.65 * x)
        }.minByOrNull { it.pt.y - 0.3 * it.pt.x }
        return g
    }

    private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"

    /** Épaisseur de la plume, hauteurs et pentes des raccords d'après les traits réels des lettres sans accent. */
    private fun measure(letters: Map<String, List<Poly>>): Style? {
        val tops = letters.filterKeys { it in "acemnorsuvxz" }.values.map { cs -> cs.maxOf { c -> c.p.maxOf { it.y } } }
        val ref = letters.filterKeys { it in "acdehilmnorstuv" }.values
        if (tops.size < 6 || ref.size < 6) return null
        val s = Style(median(tops)); val x = s.x
        if (x < 50) return null
        s.w = median(ref.map { cs -> 2 * abs(cs.sumOf { it.area }) / cs.sumOf { it.len } })
        if (s.w < 2) return null
        val an = letters.mapNotNull { (c, cs) -> analyse(cs, x, s.w, c)?.let { c to it } }
        val ws = an.flatMap { (_, g) -> g.tips.flatMap { it.w.take(12) } }
        if (ws.isEmpty()) return null
        s.w = median(ws)
        val low = ArrayList<Double>(); val high = ArrayList<Double>(); val sl = ArrayList<Double>(); val reach = ArrayList<Double>(); val free = ArrayList<Double>()
        var exits = 0; var entries = 0
        an.forEach { (c, g) ->
            g.entry?.let { t -> if (t.d.last() > 0.12 * x) { entries++; if (t.pt.y < 0.2 * x) reach += t.m.maxOf { it.y } / x } }
            val t = g.exit
            if (t != null && t.d.last() >= 0.12 * x) {
                exits++
                if (c in "acdehiklmntux") { low += t.pt.y / x; free += t.m.minOf { it.y } / x; sl += angleOf(t.out) }
                if (c in "ovw") high += t.pt.y / x
            }
        }
        s.exits = exits.toDouble() / an.size; s.entries = entries.toDouble() / an.size
        // Raccord bas : là où presque toutes les attaques et toutes les sorties sont encore détachées de leur lettre.
        free.sort(); reach.sort()
        val lo = if (free.isEmpty()) 0.12 else free[min(free.size - 1, (free.size * 0.9).toInt())]
        val hi = if (reach.isEmpty()) 0.3 else reach[reach.size / 10]
        s.low = ((lo + hi) / 2).coerceIn(0.14, 0.24) * x
        s.angle = ((if (sl.isEmpty()) 38.0 else median(sl)) - 6).coerceIn(26.0, 40.0)
        s.high = ((if (high.isEmpty()) 0.9 else median(high)) - 0.24).coerceIn(0.62, 0.72) * x
        return s
    }

    // ---------------- traits ----------------

    /** Courbe de p0 (direction d0) à p1 (direction d1), avec ses épaisseurs. */
    private fun ribbon(p0: V, d0: V, w0: Double, p1: V, d1: V, w1: Double): List<Node> {
        val l = hypot(p1.x - p0.x, p1.y - p0.y); val h = 0.38 * l
        val c0 = V(p0.x + d0.x * h, p0.y + d0.y * h); val c1 = V(p1.x - d1.x * h, p1.y - d1.y * h); val n = max(6, (l / 9).toInt())
        return (0..n).map { i ->
            val t = i.toDouble() / n; val u = 1 - t
            fun at(a: Double, b: Double, c: Double, d: Double) = u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d
            fun der(a: Double, b: Double, c: Double, d: Double) = 3 * u * u * (b - a) + 6 * u * t * (c - b) + 3 * t * t * (d - c)
            Node(V(at(p0.x, c0.x, c1.x, p1.x), at(p0.y, c0.y, c1.y, p1.y)), norm(der(p0.x, c0.x, c1.x, p1.x), der(p0.y, c0.y, c1.y, p1.y)),
                w0 + (w1 - w0) * t * t * (3 - 2 * t))
        }
    }

    private fun cap(e: Node): List<V> {
        val a0 = atan2(e.d.x, -e.d.y)
        return (1..7).map { V(e.p.x + cos(a0 - PI * it / 8) * e.w / 2, e.p.y + sin(a0 - PI * it / 8) * e.w / 2) }
    }
    private fun left(r: List<Node>) = r.map { V(it.p.x - it.d.y * it.w / 2, it.p.y + it.d.x * it.w / 2) }
    private fun right(r: List<Node>) = r.map { V(it.p.x + it.d.y * it.w / 2, it.p.y - it.d.x * it.w / 2) }
    /** Trait fermé, arrondi aux deux bouts, encre à droite. */
    private fun stroke(r: List<Node>) = left(r) + cap(r.last()) + right(r).asReversed() + cap(r.first().let { Node(it.p, neg(it.d), it.w) })

    // ---------------- raccords ----------------

    /** Sortie haute (o, v, w, b…) : le trait ne redescend pas jusqu'au raccord bas, ou finit près de la hauteur d'x. */
    private fun isHigh(g: Letter, s: Style): Boolean {
        val t = g.exit ?: return g.c in listOf("o", "v", "w", "ø")
        val end = t.m.indices.filter { t.d[it] <= 0.6 * s.x }.minOf { t.m[it].y }
        return end > s.low + 0.22 * s.x || t.pt.y > 0.75 * s.x || climbs(t, s)
    }

    /** Le trait, suivi depuis son bout, remonte sans être vraiment descendu : c'est le bras d'un b, pas une sortie basse. */
    private fun climbs(t: Tip, s: Style): Boolean {
        val hit = t.m.indices.firstOrNull { t.m[it].y <= s.low }
        if (hit != null && hit > 4) {                                                // le bras part à plat puis plonge dans la panse : une vraie sortie tourne dans l'autre sens
            val a = t.dir(2); val b = t.dir(hit)
            if (atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y) > rad(38.0) && t.pt.y > s.low + 0.15 * s.x) return true
        }
        var m = t.pt.y
        t.m.forEach { if (it.y < s.low + 0.10 * s.x || it.y < t.pt.y - 0.12 * s.x) return false; m = min(m, it.y); if (it.y > m + 0.06 * s.x) return true }
        return false
    }

    private fun exitJoin(g: Letter, s: Style, high: Boolean): Join? {
        val x = s.x; val w = s.w; val t = g.exit; val low = s.low
        if (t != null) {
            val rest = rightOf(g, t, s); val n = t.n
            if (!high) {
                val to = deg(s.angle); val hit = t.m.indices.firstOrNull { t.m[it].y <= low }; val j = t.m.indices.minBy { t.m[it].y }
                if (hit == null && t.pt.y > low && t.d[n] - t.d[j] > 0.12 * x) {     // creux au-dessus du raccord (n) : on l'abaisse jusqu'à lui
                    val i = t.nearest(t.d[j] + 0.12 * x); val p = t.m[i]
                    val jx = maxOf(t.m[j].x + 0.22 * x, rest + 0.18 * x, p.x + 0.12 * x)
                    return Join(jx, Cut(t.li, t.a[i], t.b[i], ribbon(p, neg(t.dir(i)), t.w[i], V(jx, low), to, w)))
                }
                if (hit == null && t.pt.y > low) {                                   // le bout libre commence au-dessus du raccord : trait neuf, parti de la lettre
                    val d = t.dir(n); val e = t.m[n]; val q = V(e.x + d.x * 1.3 * w, e.y + d.y * 1.3 * w)
                    val jx = maxOf(rest + 0.18 * x, q.x + 0.25 * x, e.x + 0.10 * x)
                    return Join(jx, Cut(t.li, t.a[n], t.b[n], null), ribbon(q, norm(-d.x, (-d.y).coerceIn(-0.35, 0.1)), w, V(jx, low), to, w))
                }
                val i0 = hit ?: n; val i = t.nearest(t.d[i0] + if (i0 > 0) 0.14 * x else 0.10 * x); val p = t.m[i]; val d = neg(t.dir(i))
                var jx = if (i0 > 0) t.m[i0].x else p.x + max(0.05 * x, (low - p.y) / tan(rad(((angleOf(d) + s.angle) / 2).coerceIn(16.0, 60.0))))
                jx = maxOf(jx, rest + 0.18 * x, p.x + 0.12 * x)
                if (p.y < 0 && jx - p.x > x) { g.exit = null; return exitJoin(g, s, false) }     // bas d'un jambage, trop loin du raccord : trait neuf depuis la lettre
                return Join(jx, Cut(t.li, t.a[i], t.b[i], ribbon(p, d, t.w[i], V(jx, low), to, w)))
            }
            var k = 0; val d0 = t.dir(2)                                              // racine : le début du bras, avant qu'il ne tourne dans la lettre
            for (q in t.m.indices) { val d = t.dir(q); if (t.d[q] > 0.45 * x || (q > 2 && d.x * d0.x + d.y * d0.y < 0.8)) break; k = q }
            val i = t.nearest(max(0.0, t.d[k] - 0.05 * x)); val p = t.m[i]
            val jx = maxOf(min(t.pt.x, rest + 0.4 * x), rest + 0.18 * x, p.x + 0.2 * x)
            return Join(jx, Cut(t.li, t.a[i], t.b[i], ribbon(p, neg(t.dir(i)), t.w[i], V(jx, s.high), deg(HIGH_ANGLE), w)))
        }
        if (high) {                                                                  // o, v, w sans bras : on le crée au bord droit
            val r = runs(g.body, 0.84 * x).ifEmpty { runs(g.body, 0.7 * x) }.lastOrNull() ?: return null
            val p = V(r.y - 0.6 * w, 0.84 * x); val jx = max(g.x1, p.x) + 0.16 * x
            return Join(jx, add = ribbon(p, deg(0.0), w, V(jx, s.high), deg(HIGH_ANGLE), w))
        }
        // Pas de trait de sortie : on le crée depuis le bas de la lettre, côté droit.
        val y = (0 until 12).map { 0.55 * w + 0.04 * x * it }.firstOrNull { v -> runs(g.body, v).lastOrNull()?.let { it.y > g.x1 - 0.35 * x } == true } ?: return null
        val r = runs(g.body, y).last(); val p = V(max(r.y - w * 0.6, (r.x + r.y) / 2), y)
        val xr = max(r.y, (0 until 12).flatMap { runs(g.body, x * 0.6 * it / 11) }.maxOfOrNull { it.y } ?: r.y); val jx = xr + 0.10 * x
        return Join(jx, add = ribbon(p, deg(4.0), w, V(jx, low), deg(s.angle), w))
    }

    /** Bord droit de la lettre sans son trait de sortie, au-dessus du raccord bas. */
    private fun rightOf(g: Letter, t: Tip, s: Style): Double {
        val x = s.x; var best = -1e9
        for (k in 0 until 16) {
            val y = s.low + 0.12 * x + (0.88 * x - s.low) * k / 15
            runs(g.body, y).forEach { r -> if (r.y > best && t.m.none { abs(it.y - y) < 0.06 * x && it.x >= r.x - 2 && it.x <= r.y + 2 }) best = r.y }
        }
        return best
    }

    /** Creux du contour (l'attaque quitte la lettre) près de l'abscisse u0, dans le sens donné ; null si le contour file droit. */
    private fun notch(c: Poly, u0: Double, sign: Int, w: Double): Double? {
        var best: Double? = null; var bt = rad(32.0)
        for (k in -6..30) {
            val u = u0 + sign * k * 0.1 * w; val q = 0.5 * w
            val p = c.at(u); val a = c.at(u - q).let { norm(p.x - it.x, p.y - it.y) }; val b = c.at(u + q).let { norm(it.x - p.x, it.y - p.y) }
            val turn = atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y)           // à gauche = creux
            if (turn > bt) { bt = turn; best = u } else if (best != null && turn < bt - 0.35) break
        }
        return best
    }

    /** Bord gauche de la lettre sans son trait d'attaque. */
    private fun leftOf(g: Letter, t: Tip, s: Style): Double {
        val x = s.x; var best = 1e9
        for (k in 0 until 20) {
            val y = x * (0.02 + 0.98 * k / 19)
            runs(g.body, y).forEach { r -> if (r.x < best && t.m.none { abs(it.y - y) < 0.06 * x && it.x >= r.x - 2 && it.x <= r.y + 2 }) best = r.x }
        }
        return best
    }

    /** Flanc gauche de la lettre (hauteur, intervalle d'encre), à la hauteur la plus proche de y0 entre lo et hi (en hauteur d'x). */
    private fun flank(g: Letter, s: Style, y0: Double, lo: Double, hi: Double): Pair<Double, V> {
        val fl = (0..Math.round((hi - lo) / 0.04).toInt()).map { s.x * (lo + 0.04 * it) }.sortedBy { abs(it - y0) }.mapNotNull { v -> runs(g.body, v).firstOrNull()?.let { v to it } }
        if (fl.isEmpty()) return y0 to V(g.x0, g.x0 + s.w)
        return fl.firstOrNull { it.second.x < g.x0 + 0.3 * s.x } ?: fl.minBy { it.second.x }
    }

    /** À appeler pour l'attaque basse d'abord : une « attaque » prise au milieu de la lettre est alors écartée, et l'on s'appuie sur le flanc. */
    private fun entryJoin(g: Letter, s: Style, high: Boolean): Join? {
        val j = entryRaw(g, s, high); val t = g.entry
        if (high || j?.cut == null || t == null || j.x <= leftOf(g, t, s) + 0.25 * s.x) return j
        g.entry = null
        return entryRaw(g, s, false)
    }

    private fun entryRaw(g: Letter, s: Style, high: Boolean): Join? {
        val x = s.x; val w = s.w; val y = if (high) s.high else s.low; val to = deg(if (high) HIGH_ANGLE else s.angle)
        g.entry?.let { t ->
            if (high) stemJoin(g, s, t)?.let { return it }
            val i: Int; val jx: Double
            if (!high) {
                // Point le plus bas du départ : certaines attaques plongent avant de monter.
                val dip = t.m.indices.filter { t.d[it] <= 0.6 * x }.minBy { t.m[it].y }; val below = min(t.pt.y, t.m[dip].y) < s.low
                val i0 = (dip..t.n).firstOrNull { t.m[it].y >= s.low }
                if (below && i0 != null) {                                  // attaque venue de la base : coupée à la hauteur du raccord
                    i = t.nearest(t.d[i0] + 0.16 * x); jx = min(t.m[i0].x, t.m[i].x - 0.08 * x)
                } else if (below) {                                         // l'attaque entre dans la lettre avant le raccord (e) : trait neuf jusque dans la lettre
                    val e = t.m[t.n]; val d = t.dir(t.n); val q = V(e.x + d.x * 0.8 * w, max(e.y + d.y * 0.8 * w, s.low + 0.05 * x))
                    val v = min(e.x - 0.10 * x, q.x - 0.24 * x)
                    return Join(v, Cut(t.li, t.a[t.n], t.b[t.n], null), ribbon(V(v, y), to, w, q, deg(28.0), 0.8 * w))
                } else {
                    i = t.nearest(0.08 * x); val p = t.m[i]
                    val a = ((angleOf(t.dir(i)) + s.angle) / 2).coerceIn((30 + 45 * (p.y - s.low) / x).coerceIn(30.0, 64.0), 66.0)
                    jx = p.x - max(0.10 * x, (p.y - s.low) / tan(rad(a)))
                }
            } else {
                val lo = if (t.pt.y < 0.3 * x) t.m.indices.filter { t.d[it] <= 0.6 * x }.minBy { t.m[it].y } else 0
                var k = lo; var top = t.m[lo].y                                      // première montée, petites hésitations comprises
                for (q in lo..t.n) {
                    val v = t.m[q].y
                    if (v > 0.78 * x || v < top - 0.05 * x) break
                    if (v >= top) { top = v; k = q }
                }
                while (k > lo && t.dir(k).y <= 0.2) k--
                i = if (k == lo || t.m[k].y - t.m[lo].y < 0.08 * x) t.nearest(t.d[lo] + 0.08 * x) else k
                jx = t.m[i].x - max(0.24 * x, 0.8 * (s.high - t.m[i].y))
            }
            return Join(jx, Cut(t.li, t.a[i], t.b[i], ribbon(t.m[i], neg(t.dir(i)), t.w[i], V(jx, y), neg(to), w)))
        }
        g.up?.let { t ->                                                             // la lettre commence par un jambage : on monte jusqu'à son sommet
            val p = t.m[t.nearest(0.12 * x)]; val jx = p.x - max(0.24 * x, (p.y - y) / tan(rad((s.angle + 68) / 2)))
            return Join(jx, add = ribbon(V(jx, y), to, w, p, deg(if (high) 40.0 else 68.0), w))
        }
        if (!high && g.c == "x") {                                                   // x : le trait monte jusqu'au crochet du haut
            val (yp, r) = flank(g, s, 0.86 * x, 0.7, 0.98); val p = V(r.x + min(0.5 * w, (r.y - r.x) / 2), yp); val jx = p.x - (yp - s.low) / tan(rad(62.0))
            return Join(jx, add = ribbon(V(jx, y), to, w, p, deg(40.0), w))
        }
        if (!high) {                                                                 // panse : le trait monte s'appuyer sur son flanc
            val (yp, r) = flank(g, s, 0.45 * x, 0.24, 0.8); val p = V(r.x + min(0.5 * w, (r.y - r.x) / 2), yp)
            val jx = p.x - max(0.14 * x, (yp - s.low) / tan(rad((s.angle + 62) / 2)))
            return Join(jx, add = ribbon(V(jx, y), to, w, p, deg(62.0), w))
        }
        val (yp, r) = flank(g, s, s.high, 0.06, 0.94)
        val p = V(r.x + min(0.55 * w, (r.y - r.x) / 2), yp); val jx = min(r.x - 0.02 * x, g.x0 + 0.06 * x)
        return Join(jx, add = ribbon(V(jx, y), to, w, p, deg(12.0), w))
    }

    /** Après une sortie haute, i, u, j, p, t… : l'attaque depuis la base disparaît, le bras rejoint directement le haut du jambage. */
    private fun stemJoin(g: Letter, s: Style, t: Tip): Join? {
        val x = s.x; val w = s.w; val n = t.n; val c = t.poly
        if (t.pt.y > 0.3 * x || t.m.maxOf { it.y } > 0.80 * x) return null
        val r = runs(g.body, 0.82 * x).firstOrNull() ?: return null
        if (r.y - r.x > 2.6 * w) return null
        val a = notch(c, t.a[n], -1, w) ?: return null                               // a : dessous de l'attaque, contre le jambage ; b : dessus
        val b = notch(c, t.b[n], 1, w) ?: run {                                      // pas de creux au-dessus : on remonte le flanc jusqu'à 0,72 hauteur d'x
            var v = t.b[n]
            while (c.at(v).y < 0.72 * x && v - t.b[n] < 8 * w) v += 0.1 * w
            v
        }
        val pa = c.at(a); val pb = c.at(b)
        if (pb.y < pa.y || abs(pa.x - pb.x) > 0.4 * x) return null
        // Flanc gauche du jambage, caché par l'attaque : flanc droit moins l'épaisseur.
        fun rightAt(y: Double, from: Double) = runs(g.body, y).firstOrNull { it.y > from }?.y ?: (from + w)
        val wa = (rightAt(pa.y, pa.x + 0.1 * w) - pa.x).coerceIn(0.6 * w, 1.6 * w); val wb = (rightAt(pb.y, pb.x + 0.1 * w) - pb.x).coerceIn(0.6 * w, 1.6 * w)
        val side = (1..5).map { k ->
            val f = k / 6.0; val y = pa.y + (pb.y - pa.y) * f; val v = pa.x + (pb.x - pa.x) * f
            V(v - (v - (rightAt(y, v) - wa - (wb - wa) * f).coerceIn(v - 0.9 * w, v)) * minOf(1.0, 3 * f, 3 - 3 * f), y)
        }
        val p = V(r.x + 0.55 * w, 0.82 * x); val jx = p.x - 0.36 * x
        return Join(jx, Cut(t.li, a, b, null, side), ribbon(V(jx, s.high), deg(HIGH_ANGLE), w, p, deg(42.0), w))
    }

    /** Contours de la lettre avec ses raccords : hors des coupes, les sommets d'origine sont gardés. */
    private fun shape(cs: List<Poly>, joins: List<Join>): List<List<V>> {
        val cuts = joins.mapNotNull { it.cut }.groupBy { it.li }
        val out = cs.mapIndexed { i, c ->
            val cc = cuts[i]?.sortedBy { mod(it.a, c.len) } ?: return@mapIndexed c.p
            val pts = ArrayList<V>()
            cc.forEachIndexed { n, k ->
                val b = mod(k.b, c.len); val next = mod(cc[(n + 1) % cc.size].a, c.len)
                k.ribbon?.let { r -> pts += left(r).drop(1); pts += cap(r.last()); pts += right(r).asReversed().dropLast(1) }
                pts += k.mid
                val span = mod(next - b, c.len).let { if (it == 0.0) c.len else it }
                pts += c.at(b)
                pts += c.p.indices.map { mod(c.s[it] - b, c.len) to c.p[it] }.filter { it.first > 1e-6 && it.first < span - 1e-6 }.sortedBy { it.first }.map { it.second }
                pts += c.at(next)
            }
            pts
        }
        return out + joins.mapNotNull { it.add }.map { stroke(it) }
    }

    private fun overlap(a: Join, b: Join, cs: List<Poly>): Boolean {
        val p = a.cut ?: return false; val q = b.cut ?: return false
        if (p.li != q.li) return false
        val l = cs[p.li].len
        return mod(q.a - p.a, l) < mod(p.b - p.a, l) || mod(p.a - q.a, l) < mod(q.b - q.a, l)
    }

    // ---------------- police ----------------

    private fun polys(g: FontBuilder.Glyph): List<Poly> =
        FontBuilder.orient(g.contours, outerClockwise = true).filter { it.n > 2 }.map { c -> Poly((0 until c.n).map { V(c.x[it].toDouble(), c.y[it].toDouble()) }) }

    private fun glyph(name: String, unicode: Int?, cs: List<List<V>>, dx: Double, advance: Double, merge: Boolean): FontBuilder.Glyph {
        val raw = cs.map { c -> FontBuilder.Contour(IntArray(c.size) { Math.round(c[it].x + dx).toInt() }, IntArray(c.size) { Math.round(c[it].y).toInt() }) }
        return FontBuilder.Glyph(name, unicode, max(1, Math.round(advance).toInt()), if (merge) FontBuilder.union(raw) else raw)
    }

    private fun isLower(cp: Int) = Character.getType(cp) == Character.LOWERCASE_LETTER.toInt()
    private fun isUpper(cp: Int) = Character.getType(cp) == Character.UPPERCASE_LETTER.toInt()

    /** Mesures de l'écriture d'une police ; null si elle n'a pas assez de minuscules. */
    fun style(f: FontBuilder.Font): Style? = measure(f.glyphs.filter { it.unicode in 0x61..0x7A && it.contours.isNotEmpty() }.associate { String(Character.toChars(it.unicode!!)) to polys(it) })

    /**
     * Police liée, ou null si l'écriture est détachée (script) ou ne se mesure pas. [force] lie aussi une écriture détachée.
     * La forme reliée des deux côtés prend la place du caractère : dans une appli qui ignore calt, les lettres se touchent encore.
     */
    fun link(f: FontBuilder.Font, force: Boolean = false): FontBuilder.Font? {
        val s = style(f) ?: return null
        if (!s.cursive && !force) return null
        val glyphs = f.glyphs.toMutableList()
        val init = HashMap<Int, Int>(); val fina = HashMap<Int, Int>(); val isol = HashMap<Int, Int>(); val medh = HashMap<Int, Int>(); val finh = HashMap<Int, Int>()
        val caps = HashMap<Int, Int>(); val high = HashSet<Int>()
        val alt = f.alternates.flatMap { (g, list) -> list.map { it to g } }.toMap()
        fun add(g: FontBuilder.Glyph) = glyphs.size.also { glyphs += g }
        f.glyphs.forEachIndexed { gid, g ->
            val cp = g.unicode ?: alt[gid]?.let { f.glyphs[it].unicode } ?: return@forEachIndexed
            if (g.contours.isEmpty() || !Character.isLetter(cp)) return@forEachIndexed
            val c = base(String(Character.toChars(cp)))
            if (isUpper(cp)) {
                // Capitale : liée à la minuscule qui suit seulement si elle finit par un vrai trait de sortie, bas et tourné vers la droite.
                val cs = polys(g); val l = analyse(cs, s.x, s.w, c) ?: return@forEachIndexed; val t = l.exit ?: return@forEachIndexed
                if (t.out.x < 0.5 || t.pt.y > 0.6 * s.x || t.d.last() < 0.2 * s.x || isHigh(l, s)) return@forEachIndexed
                val j = exitJoin(l, s, false) ?: return@forEachIndexed
                caps[gid] = add(glyph(g.name + ".init", null, shape(cs, listOf(j)), 0.0, j.x, true))
                return@forEachIndexed
            }
            if (!isLower(cp)) return@forEachIndexed
            val cs = polys(g); val l = analyse(cs, s.x, s.w, c) ?: return@forEachIndexed
            val hi = isHigh(l, s); var ex = exitJoin(l, s, hi) ?: return@forEachIndexed
            val low = entryJoin(l, s, false) ?: return@forEachIndexed; val top = entryJoin(l, s, true) ?: return@forEachIndexed
            if (overlap(low, ex, cs) || overlap(top, ex, cs)) { l.exit = null; ex = exitJoin(l, s, hi) ?: return@forEachIndexed }
            if (hi) high += gid
            val adv = g.advance.toDouble()
            glyphs[gid] = glyph(g.name, g.unicode, shape(cs, listOf(low, ex)), -low.x, ex.x - low.x, true)
            isol[gid] = add(FontBuilder.Glyph(g.name + ".isol", null, g.advance, g.contours))
            init[gid] = add(glyph(g.name + ".init", null, shape(cs, listOf(ex)), 0.0, ex.x, true))
            medh[gid] = add(glyph(g.name + ".medh", null, shape(cs, listOf(top, ex)), -top.x, ex.x - top.x, true))
            fina[gid] = add(glyph(g.name + ".fina", null, shape(cs, listOf(low)), -low.x, adv - low.x, true))
            finh[gid] = add(glyph(g.name + ".finh", null, shape(cs, listOf(top)), -top.x, adv - top.x, true))
        }
        if (isol.isEmpty()) return null
        return FontBuilder.Font(f.family, glyphs, f.alternates, Joins(init, fina, isol, medh, finh, caps, high))
    }
}
