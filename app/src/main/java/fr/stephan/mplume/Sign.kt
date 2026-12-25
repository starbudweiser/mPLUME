package fr.stephan.mplume

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicTextField
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

/** Signature manuscrite : exports PNG, PDF et TTF. Tracés en vrais millimètres d'écran, y vers le bas, 0 sur la ligne. */
object Sign {
    enum class Format(val ext: String, val mime: String) { PNG("png", "image/png"), PDF("pdf", "application/pdf"), TTF("ttf", "font/ttf") }

    val WEIGHTS = floatArrayOf(0.65f, 1f, 1.5f)
    val COLORS = intArrayOf(0xFF111111.toInt(), 0xFF1D2B4F.toInt(), 0xFF0B4FC4.toInt())
    val PAPER = Color(0xFFFBF7EE)
    const val MARGIN = 1f
    const val PNG_WIDTH = 2000
    private const val PNG_MAX_HEIGHT = 4000

    /** Limites de l'encre, épaisseur comprise, en mm. */
    fun bounds(t: Trace, weight: Float): RectF {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        t.strokes.forEach { s ->
            for (i in 0 until s.n) {
                val w = Measure.inkWidth(Measure.NIB * weight, s.pr(i)) / 2
                r.left = minOf(r.left, s.x(i) - w); r.right = maxOf(r.right, s.x(i) + w)
                r.top = minOf(r.top, s.y(i) - w); r.bottom = maxOf(r.bottom, s.y(i) + w)
            }
        }
        return r
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    fun png(t: Trace, weight: Float, color: Int): ByteArray {
        val b = bounds(t, weight); val w = b.width() + 2 * MARGIN; val h = b.height() + 2 * MARGIN
        val k = minOf(PNG_WIDTH / w, PNG_MAX_HEIGHT / h)
        val bmp = Bitmap.createBitmap(Math.round(w * k), ceil(h * k).toInt().coerceAtMost(PNG_MAX_HEIGHT), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate((MARGIN - b.left) * k, (MARGIN - b.top) * k)
        c.drawPath(FontBuilder.shapes(t, k, weight, 1f), paint(color))
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it); bmp.recycle() }.toByteArray()
    }

    /** Une page à la taille réelle de l'encre, en tracé vectoriel. */
    fun pdf(t: Trace, weight: Float, color: Int): ByteArray {
        val b = bounds(t, weight); val pt = 72f / 25.4f
        val pw = ceil((b.width() + 2 * MARGIN) * pt).toInt(); val ph = ceil((b.height() + 2 * MARGIN) * pt).toInt()
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, 1).create())
            // Le tracé est calculé à 100 unités par mm puis réduit : la précision ne dépend pas de la taille de la page.
            val f = pt / 100f
            page.canvas.translate(pw / 2f - b.centerX() * pt, ph / 2f - b.centerY() * pt)
            page.canvas.scale(f, f)
            page.canvas.drawPath(FontBuilder.shapes(t, 100f, weight, 4f), paint(color))
            doc.finishPage(page)
            return ByteArrayOutputStream().also { doc.writeTo(it) }.toByteArray()
        } finally { doc.close() }
    }

    /** a et A : signature, b et B : paraphe, c et C : variante. Même échelle pour toutes ; chaque dessin tient entre -300 et 950. */
    fun font(traces: List<Trace?>, weight: Float, family: String): FontBuilder.Font {
        val boxes = traces.map { t -> t?.let { bounds(it, weight) } }
        val k = minOf(1000f / boxes.filterNotNull().maxOf { it.height() }, 8000f / boxes.filterNotNull().maxOf { it.width() })
        val glyphs = mutableListOf(FontBuilder.notdef(), FontBuilder.Glyph("space", 0x20, 300, emptyList()))
        for (upper in listOf(true, false)) traces.forEachIndexed { i, t ->
            if (t == null) return@forEachIndexed
            val cs = FontBuilder.outline(t, k, weight)
            check(cs.isNotEmpty()) { "tracé" }
            val top = cs.maxOf { it.y.max() }; val low = cs.minOf { it.y.min() }
            val dy = if (top > FontFile.ASC) FontFile.ASC - top else if (low < FontFile.DESC) FontFile.DESC - low else 0
            val xMin = cs.minOf { it.x.min() }; val xMax = cs.maxOf { it.x.max() }
            val cp = (if (upper) 'A' else 'a').code + i
            glyphs += FontBuilder.Glyph(cp.toChar().toString(), cp, xMax - xMin + 80, cs.map { it.shifted(40 - xMin, dy) })
        }
        return FontBuilder.Font(family, glyphs, emptyList())
    }
}

/** La signature ajustée à son cadre, sur papier clair. */
@Composable
fun SignPreview(t: Trace?, weight: Float, color: Int, modifier: Modifier) {
    val b = remember(t, weight) { t?.let { Sign.bounds(it, weight) } }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Sign.PAPER), contentAlignment = Alignment.Center) {
        if (t == null || b == null) Txt(stringResource(R.string.sign_todo), 15.sp, Color(0xFF5C533D), maxLines = 1)
        else Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val k = minOf(size.width / b.width(), size.height / b.height())
            ink(t, size.width / 2 - b.centerX() * k, size.height / 2 - b.centerY() * k, k, Color(color), Measure.NIB * weight)
        }
    }
}

/** Accueil : à part des chapitres, ne compte pas dans l'avancement de la police. */
@Composable
fun SignCard(app: App) {
    val s = app.store; val p = LocalPal.current
    @Suppress("UNUSED_VARIABLE") val v = s.version
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surf).tap { app.go(Scr.SignS) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        SignPreview((0..2).firstNotNullOfOrNull { s.sign(it) }, Sign.WEIGHTS[s.signWeight], Sign.COLORS[s.signColor], Modifier.size(220.dp, 90.dp))
        Column(Modifier.weight(1f)) {
            Txt(stringResource(R.string.sign_title), 18.sp, weight = FontWeight.Bold)
            Txt(stringResource(R.string.sign_sub), 15.sp, p.mu)
        }
        Txt("›", 28.sp, p.mu)
    }
}

/** Ma signature : tout sur une page (maquette A). */
@Composable
fun SignScreen(app: App) {
    val s = app.store; val p = LocalPal.current
    @Suppress("UNUSED_VARIABLE") val v = s.version
    var ver by remember { mutableIntStateOf(0) }
    var cleared by remember { mutableStateOf<Pair<Int, Trace>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val t = s.sign(ver)
    val weight = Sign.WEIGHTS[s.signWeight]; val color = Sign.COLORS[s.signColor]
    val ready = !busy && (if (Sign.Format.entries[s.signFormat] == Sign.Format.TTF) s.signed else t != null)
    fun run(share: Boolean) { busy = true; status = null; app.saveSign(ver, share) { ok, msg -> busy = false; status = if (msg.isEmpty()) null else ok to msg } }
    Screen(stringResource(R.string.sign_title), null, onBack = { app.go(Scr.Home) }, foot = {
        Btn(stringResource(R.string.share_font), Kind.SEC, enabled = ready) { run(true) }
        Btn(stringResource(R.string.sign_save), Kind.PRI, Modifier.weight(1f), enabled = ready) { run(false) }
    }) {
        Seg(listOf(stringResource(R.string.sign_v1), stringResource(R.string.sign_v2), stringResource(R.string.sign_v3)), ver) { ver = it; status = null }
        val dm = app.act.resources.displayMetrics
        val mm = (dm.xdpi.takeIf { it in 100f..700f } ?: dm.densityDpi.toFloat()) / 25.4f
        val guide = LocalPal.current.let { SandPal.g1 }.toArgb()
        PaperPad(Modifier.weight(1f).heightIn(min = 200.dp), "sign-$ver", t?.strokes?.map { Placed(0, it) } ?: emptyList(),
            paper = Sign.PAPER, inkColor = Color(color), weight = weight,
            onStroke = { _, st -> s.setSign(ver, Trace((s.sign(ver)?.strokes ?: emptyList()) + st)); cleared = null; status = null }) { w, h, f ->
            val base = h * 0.64f
            Geo(listOf(Zone(0f, 0f, w.toFloat(), h.toFloat(), 40f * f, base, mm))) { c ->
                val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = guide; strokeWidth = 1.2f * f; style = Paint.Style.STROKE
                    pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f * f, 5f * f), 0f) }
                c.drawLine(20f * f, base, w - 20f * f, base, dots)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn(stringResource(R.string.sign_undo), Kind.SEC, Modifier.weight(1f), enabled = t != null) { s.setSign(ver, t?.let { Trace(it.strokes.dropLast(1)) }); status = null }
            val back = cleared?.takeIf { it.first == ver && t == null }
            Btn(stringResource(if (back != null) R.string.sign_restore else R.string.sign_clear), Kind.SEC, Modifier.weight(1f), enabled = t != null || back != null) {
                if (back != null) { s.setSign(ver, back.second); cleared = null } else { cleared = t?.let { ver to it }; s.setSign(ver, null) }
                status = null
            }
        }
        Card {
            Txt(stringResource(R.string.sign_stroke), 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            Seg(listOf(stringResource(R.string.sign_thin), stringResource(R.string.sign_normal), stringResource(R.string.sign_thick)), s.signWeight) { s.chooseSign(weight = it) }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.sign_black, R.string.sign_night, R.string.sign_blue).forEachIndexed { i, name ->
                    val on = i == s.signColor
                    Row(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(9.dp)).background(if (on) p.sel else Color.Transparent).tap { s.chooseSign(color = i) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Box(Modifier.size(20.dp).clip(CircleShape).background(Sign.PAPER).padding(2.dp).clip(CircleShape).background(Color(Sign.COLORS[i])))
                        Txt(stringResource(name), 16.sp, if (on) p.tx else p.mu, if (on) FontWeight.SemiBold else FontWeight.Normal, Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
            }
        }
        Card {
            Txt(stringResource(R.string.sign_name), 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            BasicTextField(s.signName, { s.saveSignName(it.take(60)); status = null }, singleLine = true, textStyle = TextStyle(color = p.tx, fontSize = 20.sp),
                cursorBrush = SolidColor(p.acc),
                modifier = Modifier.padding(bottom = 12.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(p.sunk).padding(horizontal = 16.dp),
                decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (s.signName.isEmpty()) Txt(stringResource(R.string.sign_file), 20.sp, p.mu)
                    inner()
                } })
            Txt(stringResource(R.string.sign_format), 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            Seg(Sign.Format.entries.map { it.name }, s.signFormat) { s.chooseSign(format = it); status = null }
            val st = status
            Txt(st?.second ?: stringResource(listOf(R.string.sign_png, R.string.sign_pdf, R.string.sign_ttf)[s.signFormat]), 15.sp,
                if (st == null) p.mu else if (st.first) p.ok else p.warn, if (st == null) FontWeight.Normal else FontWeight.SemiBold, Modifier.padding(top = 10.dp))
        }
    }
}
