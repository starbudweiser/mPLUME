package fr.stephan.mplume

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Un trait : points à plat, 5 nombres par point.
 * x, y en mm à l'échelle du gabarit (hauteur d'x des guides = 6 mm, texte = 4 mm), y vers le bas, 0 sur la ligne de base ;
 * t en ms depuis le début du trait, pression de 0 à 1, inclinaison en degrés.
 */
class Stroke(val p: FloatArray) {
    val n get() = p.size / 5
    fun x(i: Int) = p[i * 5]
    fun y(i: Int) = p[i * 5 + 1]
    fun t(i: Int) = p[i * 5 + 2]
    fun pr(i: Int) = p[i * 5 + 3]
    fun tilt(i: Int) = p[i * 5 + 4]
    val minX by lazy { (0 until n).minOfOrNull { x(it) } ?: 0f }
    val maxX by lazy { (0 until n).maxOfOrNull { x(it) } ?: 0f }
    val minY by lazy { (0 until n).minOfOrNull { y(it) } ?: 0f }
    val maxY by lazy { (0 until n).maxOfOrNull { y(it) } ?: 0f }

    /** Mise à l'échelle k autour de (ox, 0), puis décalage. */
    fun moved(ox: Float, k: Float, dx: Float, dy: Float) = Stroke(p.copyOf().also {
        for (i in 0 until n) { it[i * 5] = (x(i) - ox) * k + dx; it[i * 5 + 1] = y(i) * k + dy }
    })
}

class Trace(val strokes: List<Stroke>) {
    val empty get() = strokes.isEmpty()
    val minX get() = strokes.minOfOrNull { it.minX } ?: 0f
    val maxX get() = strokes.maxOfOrNull { it.maxX } ?: 0f
    val minY get() = strokes.minOfOrNull { it.minY } ?: 0f
    val maxY get() = strokes.maxOfOrNull { it.maxY } ?: 0f
}

enum class Ch { LOWER, UPPER, DIGITS, ACCENTS, PUNCT }

/** Une case du gabarit : caractère et n° de série (2 = le second e, a, s, t des minuscules). */
class Item(val char: String, val variant: Int, val ch: Ch) {
    val key = char.codePoints().toArray().joinToString("-") { Integer.toHexString(it) } + "_" + variant
    val label = if (variant > 1) "$char·$variant" else char
}

/** Même contenu que TypoTemplate.swift de mFONTS (source unique : à garder identique). */
object Tpl {
    val lower = "abcdefghijklmnopqrstuvwxyz".map { it.toString() }
    val upper = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".map { it.toString() }
    val digits = "0123456789".map { it.toString() }
    val accented = "à â ä á ç é è ê ë í î ï ì ó ô ö ò ú ù û ü ÿ ñ œ æ ß ø å ã õ".split(" ")
    val marks = listOf("´", "`", "^", "¨", "~", "¸", "˚", "Æ", "¿", "¡")
    val punctuation = listOf(".", ",", ";", ":", "!", "?", "'", "’", "\"", "«", "»", "(", ")", "[", "]", "-", "–", "—", "/", "…")
    val symbols = listOf("@", "#", "&", "*", "+", "−", "=", "%", "€", "$", "£", "¥", "_", "<", ">", "|", "\\", "°", "§", "©")

    val chapters: Map<Ch, List<Item>> = linkedMapOf(
        Ch.LOWER to lower.map { Item(it, 1, Ch.LOWER) } + listOf("e", "a", "s", "t").map { Item(it, 2, Ch.LOWER) },
        Ch.UPPER to (upper + listOf("À", "É", "Ç", "Œ")).map { Item(it, 1, Ch.UPPER) },
        Ch.DIGITS to digits.map { Item(it, 1, Ch.DIGITS) },
        Ch.ACCENTS to accented.map { Item(it, 1, Ch.ACCENTS) },
        Ch.PUNCT to (marks + punctuation + symbols).map { Item(it, 1, Ch.PUNCT) },
    )
    val all = chapters.values.flatten()
    val byKey = all.associateBy { it.key }

    val sentences: Map<String, List<String>> = mapOf(
        "fr" to listOf("Portez ce vieux whisky au juge blond qui fume.", "Elles entrent tranquillement dans la maison.", "Le chat noir dort sous la table, près du feu.",
            "Quatre oiseaux chantaient au-dessus des toits.", "Bientôt, l'été reviendra avec ses longues soirées.", "Mme Rousseau a payé 12,50 € le 24/12/2026 à 18 h.",
            "Il faut apprendre à écrire comme on respire."),
        "en" to listOf("The quick brown fox jumps over the lazy dog.", "She sells seashells by the quiet seashore.", "We will meet at the little bookshop at noon.",
            "Every morning the old ferry crosses the river.", "Please bring three apples and a jar of honey.", "Mr Wallace paid $12.50 on 24/12/2026 at 6 pm.",
            "Writing by hand should feel like breathing."),
        "es" to listOf("El veloz murciélago hindú comía feliz cardillo y kiwi.", "Ellas entran tranquilamente en la casa.", "El gato negro duerme bajo la mesa, junto al fuego.",
            "Cuatro pájaros cantaban sobre los tejados.", "Pronto volverá el verano con sus largas tardes.", "La Sra. Ruiz pagó 12,50 € el 24/12/2026 a las 18 h.",
            "Hay que aprender a escribir como se respira."),
        "it" to listOf("Quel vituperabile xenofobo zelante assaggia il whisky ed esclama alleluja!", "Loro entrano tranquillamente nella casa.", "Il gatto nero dorme sotto il tavolo, vicino al fuoco.",
            "Quattro uccelli cantavano sopra i tetti.", "Presto tornerà l'estate con le sue lunghe serate.", "La sig.ra Rossi ha pagato 12,50 € il 24/12/2026 alle 18.",
            "Bisogna imparare a scrivere come si respira."),
    )

    fun phrases(lang: String) = sentences[lang] ?: sentences.getValue("en")

    /** Les 8 lignes du texte de liaison : 7 phrases + une libre (null). */
    fun models(lang: String): List<String?> = phrases(lang) + listOf(null)

    /** Phrase témoin d'un chapitre, écrite avec les lettres déjà saisies. */
    fun witness(ch: Ch, lang: String): String {
        val loc = Locale(lang)
        fun letters(s: String) = s.filter { it.isLetter() || it == ' ' }.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
        return when (ch) {
            Ch.LOWER -> letters(phrases(lang)[0].lowercase(loc))
            Ch.UPPER -> letters(phrases(lang)[0].uppercase(loc))
            Ch.DIGITS -> phrases(lang)[5]
            Ch.ACCENTS -> accented.joinToString(" ")
            Ch.PUNCT -> (marks + punctuation + symbols).joinToString(" ")
        }
    }

    /** Paires de lettres liées à apprendre : les 60 plus fréquentes des 7 phrases de la langue. */
    fun pairs(lang: String): List<String> {
        val count = LinkedHashMap<String, Int>()
        phrases(lang).forEach { s -> bigrams(s, s.length).forEach { count[it] = (count[it] ?: 0) + 1 } }
        return count.entries.sortedByDescending { it.value }.take(60).map { it.key }
    }

    /** Paires de lettres voisines dans un même mot, jusqu'à la position end. */
    fun bigrams(s: String, end: Int): List<String> {
        val t = s.lowercase()
        return (1 until minOf(end, t.length)).filter { t[it - 1].isLetter() && t[it].isLetter() }.map { t.substring(it - 1, it + 1) }
    }

    enum class Kind { LOWER, UPPER, DIGIT, VARIANT, MARK, CHAR, SIGN }

    fun kind(item: Item) = when {
        item.variant > 1 -> Kind.VARIANT
        item.ch == Ch.LOWER -> Kind.LOWER
        item.ch == Ch.UPPER -> Kind.UPPER
        item.ch == Ch.DIGITS -> Kind.DIGIT
        item.ch == Ch.ACCENTS -> Kind.CHAR
        item.char in marks.take(7) -> Kind.MARK
        item.char in marks -> Kind.CHAR
        else -> Kind.SIGN
    }
}

data class Pen(val widthMM: Float, val pressureMean: Float, val xHeightMM: Float, val tiltDeg: Float)

class TextEntry(val model: String?, val strokes: List<Stroke>, val rows: List<Int>)

/** Saisies gardées dans le stockage privé de l'appli : un JSON par caractère et par ligne de texte. */
class Store(ctx: Context) {
    private val dir = File(ctx.filesDir, "ecriture").apply { mkdirs() }
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    val prefs = ctx.getSharedPreferences("mplume", Context.MODE_PRIVATE)!!

    var version by mutableIntStateOf(0); private set
    var loaded by mutableStateOf(false); private set
    private val glyphs = HashMap<String, Array<Trace?>>()
    val texts = arrayOfNulls<TextEntry>(8)
    var pen by mutableStateOf<Pen?>(null); private set
    var theme by mutableStateOf(prefs.getString("theme", "sand")!!); private set
    var mode by mutableStateOf(prefs.getString("mode", "A")!!); private set
    var name by mutableStateOf(prefs.getString("name", "")!!); private set

    fun chooseTheme(v: String) { theme = v; prefs.edit().putString("theme", v).apply() }
    fun chooseMode(v: String) { mode = v; prefs.edit().putString("mode", v).apply() }
    fun saveName(v: String) { name = v; prefs.edit().putString("name", v).apply() }
    var signName by mutableStateOf(prefs.getString("sign.name", "")!!); private set
    fun saveSignName(v: String) { signName = v; prefs.edit().putString("sign.name", v).apply() }

    fun load() {
        io.execute {
            val g = HashMap<String, Array<Trace?>>()
            File(dir, "glyphs").listFiles()?.forEach { f ->
                runCatching {
                    val arr = JSONObject(f.readText()).getJSONArray("t")
                    g[f.nameWithoutExtension] = Array(3) { i -> if (i < arr.length() && !arr.isNull(i)) Trace(strokes(arr.getJSONArray(i))) else null }
                }
            }
            val t = arrayOfNulls<TextEntry>(8)
            for (i in 0 until 8) runCatching {
                val f = File(dir, "text/$i.json")
                if (f.exists()) {
                    val o = JSONObject(f.readText())
                    val rows = o.optJSONArray("r")
                    // Mesure.rerow corrige aussi les traits mal rangés par les versions précédentes.
                    t[i] = Measure.rerow(TextEntry(if (o.isNull("model")) null else o.getString("model"), strokes(o.getJSONArray("s")),
                        (0 until (rows?.length() ?: 0)).map { rows!!.getInt(it) }))
                }
            }
            val sg = arrayOfNulls<Trace>(3)
            runCatching {
                val f = File(dir, "signature.json")
                if (f.exists()) { val arr = JSONObject(f.readText()).getJSONArray("t"); for (i in 0 until 3) if (!arr.isNull(i)) sg[i] = Trace(strokes(arr.getJSONArray(i))) }
            }
            val p = if (prefs.contains("pen.w")) Pen(prefs.getFloat("pen.w", 0f), prefs.getFloat("pen.p", 0f), prefs.getFloat("pen.x", 0f), prefs.getFloat("pen.t", 0f)) else null
            main.post {
                glyphs.clear(); glyphs.putAll(g); t.copyInto(texts); sg.copyInto(signs); pen = p
                loaded = true; version++
            }
        }
    }

    private fun strokes(a: JSONArray) = (0 until a.length()).map { j ->
        val pts = a.getJSONArray(j); Stroke(FloatArray(pts.length()) { pts.getDouble(it).toFloat() })
    }

    fun traces(item: Item): Array<Trace?> = glyphs[item.key] ?: arrayOfNulls(3)
    fun count(item: Item) = traces(item).count { it != null && !it.empty }
    fun done(item: Item) = count(item) > 0
    fun doneIn(ch: Ch) = Tpl.chapters.getValue(ch).count { done(it) }
    fun textDone(i: Int) = texts[i]?.strokes?.isNotEmpty() == true
    val textCount get() = (0 until 8).count { textDone(it) }

    /** Tous les tracés écrits pour un caractère (séries 1 puis 2), dans l'ordre. */
    fun pool(char: String): List<Trace> = Tpl.all.filter { it.char == char }.flatMap { traces(it).filterNotNull().filter { t -> !t.empty } }

    fun addStroke(item: Item, slot: Int, s: Stroke) {
        val t = traces(item).copyOf()
        t[slot] = Trace((t[slot]?.strokes ?: emptyList()) + s)
        put(item, t)
    }

    fun removeLast(item: Item, slot: Int): Boolean {
        val t = traces(item).copyOf()
        val list = t[slot]?.strokes ?: return false
        if (list.isEmpty()) return false
        t[slot] = if (list.size == 1) null else Trace(list.dropLast(1))
        put(item, t); return true
    }

    fun setTrace(item: Item, slot: Int, trace: Trace?) {
        val t = traces(item).copyOf(); t[slot] = trace?.takeIf { !it.empty }; put(item, t)
    }

    private fun put(item: Item, t: Array<Trace?>) {
        glyphs[item.key] = t; version++
        write(File(dir, "glyphs/${item.key}.json"), tracesJson(t))
    }

    private fun tracesJson(t: Array<Trace?>): String {
        val body = StringBuilder("{\"t\":[")
        t.forEachIndexed { i, tr ->
            if (i > 0) body.append(',')
            if (tr == null || tr.empty) body.append("null") else { body.append('['); appendStrokes(body, tr.strokes, false); body.append(']') }
        }
        return body.append("]}").toString()
    }

    // ---- Signature : trois versions (signature, paraphe, variante), à part de l'écriture

    private val signs = arrayOfNulls<Trace>(3)
    var signWeight by mutableIntStateOf(prefs.getInt("sign.w", 1)); private set
    var signColor by mutableIntStateOf(prefs.getInt("sign.c", 1)); private set
    var signFormat by mutableIntStateOf(prefs.getInt("sign.f", 0)); private set
    fun chooseSign(weight: Int = signWeight, color: Int = signColor, format: Int = signFormat) {
        signWeight = weight; signColor = color; signFormat = format
        prefs.edit().putInt("sign.w", weight).putInt("sign.c", color).putInt("sign.f", format).apply()
    }
    fun sign(i: Int): Trace? = signs[i]
    val signed get() = signs.any { it != null }
    fun setSign(i: Int, t: Trace?) {
        signs[i] = t?.takeIf { !it.empty }; version++
        write(File(dir, "signature.json"), tracesJson(signs))
    }

    fun setText(i: Int, e: TextEntry?) {
        texts[i] = e; version++
        val f = File(dir, "text/$i.json")
        if (e == null || e.strokes.isEmpty()) { io.execute { f.delete() }; return }
        val b = StringBuilder("{\"model\":").append(if (e.model == null) "null" else Json.str(e.model)).append(",\"s\":[")
        appendStrokes(b, e.strokes, false)
        b.append("],\"r\":[").append(e.rows.joinToString(",")).append("]}")
        write(f, b.toString())
    }

    /** Repartir de zéro : lettres, texte de liaison, stylo, signature et noms. Réglages et jumelage restent. */
    fun reset() {
        glyphs.clear(); texts.fill(null); signs.fill(null); pen = null; name = ""; signName = ""; version++
        prefs.edit().remove("pen.w").remove("pen.p").remove("pen.x").remove("pen.t").remove("name").remove("sign.name").apply()
        io.execute {
            File(dir, "glyphs").listFiles()?.forEach { it.delete() }
            File(dir, "text").listFiles()?.forEach { it.delete() }
            File(dir, "signature.json").delete()
        }
    }

    fun savePen(p: Pen) {
        pen = p
        prefs.edit().putFloat("pen.w", p.widthMM).putFloat("pen.p", p.pressureMean).putFloat("pen.x", p.xHeightMM).putFloat("pen.t", p.tiltDeg).apply()
    }

    private fun write(f: File, text: String) = io.execute {
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        tmp.writeText(text); tmp.renameTo(f)
    }

    /** Pour l'essai : attend que toutes les écritures soient faites. */
    fun flush() = io.submit {}.get()

    companion object {
        /** Points en [[x, y, t, p, tilt], …] quand nested, à plat sinon. */
        fun appendStrokes(b: StringBuilder, list: List<Stroke>, nested: Boolean) {
            list.forEachIndexed { j, s ->
                if (j > 0) b.append(',')
                b.append('[')
                for (i in 0 until s.n) {
                    if (i > 0) b.append(',')
                    if (nested) b.append('[')
                    b.append(Json.num(s.x(i), 3)).append(',').append(Json.num(s.y(i), 3)).append(',')
                        .append(Math.round(s.t(i)).toLong()).append(',').append(Json.num(s.pr(i).coerceIn(0f, 1f), 3)).append(',')
                        .append(Json.num(s.tilt(i), 1))
                    if (nested) b.append(']')
                }
                b.append(']')
            }
        }
    }
}

object Json {
    fun num(v: Float, d: Int): String {
        if (v.isNaN() || v.isInfinite()) return "0"
        val k = Math.pow(10.0, d.toDouble())
        val r = Math.round(v * k) / k
        if (r == 0.0) return "0"
        val s = java.math.BigDecimal(r).setScale(d, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        return s
    }

    fun str(s: String): String {
        val b = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> b.append("\\\"")
            c == '\\' -> b.append("\\\\")
            c == '\n' -> b.append("\\n")
            c == '\r' -> b.append("\\r")
            c == '\t' -> b.append("\\t")
            c < ' ' || c == ' ' || c == ' ' -> b.append(String.format(Locale.ROOT, "\\u%04x", c.code))
            else -> b.append(c)
        }
        return b.append('"').toString()
    }
}

/** Mesures sur les tracés, en mm du gabarit. */
object Measure {
    /** Épaisseur affichée : 11 % de la hauteur d'x, modulée par la pression (comme inkWidth de mHUION-E). */
    const val NIB = 0.66f
    fun inkWidth(base: Float, pressure: Float) = base * (0.4f + pressure.coerceIn(0f, 1f) * 1.1f)

    fun pressure(list: List<Stroke>): Float? {
        var s = 0.0; var n = 0
        list.forEach { st -> for (i in 0 until st.n) { s += st.pr(i); n++ } }
        return if (n == 0) null else (s / n).toFloat()
    }

    fun tilt(list: List<Stroke>): Float? {
        var s = 0.0; var n = 0
        list.forEach { st -> for (i in 0 until st.n) { s += Math.abs(st.tilt(i)); n++ } }
        return if (n == 0) null else (s / n).toFloat()
    }

    /** Pente : angle des segments plutôt verticaux, pondéré par leur longueur ; positive vers la droite. */
    fun slant(list: List<Stroke>): Float? {
        var s = 0.0; var w = 0.0
        list.forEach { st ->
            for (i in 1 until st.n) {
                val dx = (st.x(i) - st.x(i - 1)).toDouble(); val dy = (st.y(i) - st.y(i - 1)).toDouble()
                if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > 0.01) {
                    val len = Math.hypot(dx, dy)
                    s += Math.toDegrees(Math.atan(dx / -dy)) * len; w += len
                }
            }
        }
        return if (w < 1.0) null else (s / w).toFloat()
    }

    /** Hauteur d'x : médiane des sommets (points les plus hauts d'une boucle ou d'un jambage montant). */
    fun xHeight(list: List<Stroke>): Float? {
        val tops = mutableListOf<Float>()
        list.forEach { st ->
            for (i in 1 until st.n - 1) if (st.y(i) <= st.y(i - 1) && st.y(i) < st.y(i + 1) && -st.y(i) > 1.5f) tops += -st.y(i)
            if (st.n <= 2 && -st.minY > 1.5f) tops += -st.minY
        }
        if (tops.size < 2) return null
        tops.sort(); return tops[tops.size / 2]
    }

    private const val X_LETTERS = "acemnorsuvwxz"
    private const val DESC = "gjpqyfçß"

    enum class Flag { OK, EMPTY, HIGH, LOW, BIG, SMALL }

    fun flag(item: Item, t: Trace?): Flag {
        if (t == null || t.empty) return Flag.EMPTY
        val c = item.char
        val letter = c.length == 1 && (c[0].isLetterOrDigit())
        if (!letter) return Flag.OK
        val top = -t.minY; val bottom = t.maxY
        if (bottom < -1.8f) return Flag.HIGH
        if (c !in DESC.map { it.toString() } && c.lowercase() !in DESC.map { it.toString() } && bottom > 2.2f) return Flag.LOW
        if (item.ch == Ch.LOWER && c in X_LETTERS.map { it.toString() }) {
            if (top > 9.5f) return Flag.BIG
            if (top < 3f) return Flag.SMALL
        }
        if (item.ch == Ch.UPPER || item.ch == Ch.DIGITS) {
            if (top > 14f) return Flag.BIG
            if (top < 5f) return Flag.SMALL
        }
        return Flag.OK
    }

    fun toReview(store: Store, items: List<Item>) = items.filter { it -> store.traces(it).any { t -> t != null && !t.empty && flag(it, t) != Flag.OK } }

    /**
     * Écart minimal entre deux mots : 0,4 fois la hauteur médiane des traits, ce qui donne 1,6 mm pour une écriture
     * à la taille du gabarit, moins pour une écriture plus petite.
     */
    fun wordGap(e: TextEntry): Float = strokeHeight(e.strokes)?.let { (0.4f * it).coerceIn(0.4f, 2.4f) } ?: WORD_GAP

    /** Hauteur médiane des traits de plus de 0,8 mm : la taille réelle de l'écriture, quelle que soit sa position sur les lignes. */
    fun strokeHeight(list: List<Stroke>): Float? {
        val h = list.map { it.maxY - it.minY }.filter { it > 0.8f }.sorted()
        return if (h.size < 3) null else h[h.size / 2]
    }

    /** Espaces entre les mots : écarts horizontaux nets entre groupes de traits (x continus sur les lignes). */
    fun wordGaps(e: TextEntry): List<Float> {
        val gapMin = wordGap(e)
        val byRow = e.strokes.indices.groupBy { e.rows.getOrElse(it) { 0 } }
        val gaps = mutableListOf<Float>()
        byRow.values.forEach { idx ->
            val spans = idx.map { e.strokes[it].minX to e.strokes[it].maxX }.sortedBy { it.first }
            var end = Float.NaN
            spans.forEach { (a, b) ->
                if (!end.isNaN() && a - end > gapMin) gaps += a - end
                end = if (end.isNaN()) b else maxOf(end, b)
            }
        }
        return gaps
    }

    const val WORD_GAP = 1.6f

    /** Écart vertical entre deux lignes de texte, en mm (lignes de base à 95, 210, 325 dp ; 9 dp par mm). */
    const val ROW_DY = 115f / 9f

    /**
     * Range un trait de texte dans la ligne où il est écrit. Le trait est d'abord attribué à la bande où le stylet
     * se pose ; or une boucle de l ou de h, un point ou un accent commence souvent dans la bande de la ligne du dessus.
     * Un trait situé tout entier à plus de 2,5 mm sous la ligne de base de sa ligne appartient à la ligne suivante
     * (même un jambage descendant commence au-dessus).
     */
    fun rerow(z0: Int, st0: Stroke, rows: Int = 3): Pair<Int, Stroke> {
        var z = z0; var top = st0.minY
        while (z < rows - 1 && top > 2.5f) { z++; top -= ROW_DY }
        if (z == z0) return z to st0
        val dx = (z - z0) * ROW_MM; val dy = (z0 - z) * ROW_DY
        return z to Stroke(st0.p.copyOf().also { p -> for (i in 0 until st0.n) { p[i * 5] += dx; p[i * 5 + 1] += dy } })
    }

    fun rerow(e: TextEntry): TextEntry {
        val out = e.strokes.indices.map { rerow(e.rows.getOrElse(it) { 0 }, e.strokes[it]) }
        return TextEntry(e.model, out.map { it.second }, out.map { it.first })
    }

    /** Indices des traits du dernier mot écrit (ceux qui touchent le dernier groupe). */
    fun lastWord(e: TextEntry): Set<Int> {
        if (e.strokes.isEmpty()) return emptySet()
        val last = e.strokes.lastIndex
        val row = e.rows.getOrElse(last) { 0 }
        var a = e.strokes[last].minX; var b = e.strokes[last].maxX
        val out = mutableSetOf(last)
        val gap = wordGap(e)
        var grew = true
        while (grew) {
            grew = false
            e.strokes.forEachIndexed { i, s ->
                if (i !in out && e.rows.getOrElse(i) { 0 } == row && s.maxX > a - gap && s.minX < b + gap) {
                    out += i; a = minOf(a, s.minX); b = maxOf(b, s.maxX); grew = true
                }
            }
        }
        return out
    }
}
