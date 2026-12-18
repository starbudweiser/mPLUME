package fr.stephan.mplume

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Couleurs de la maquette (Socle) : clair sable par défaut, sombre en option. Aplats seulement. */
data class Pal(
    val dark: Boolean, val bg: Color, val surf: Color, val inset: Color, val sunk: Color, val ctl: Color, val sel: Color, val line: Color,
    val tx: Color, val mu: Color, val acc: Color, val acct: Color, val act: Color, val ok: Color, val warn: Color, val ink: Color,
    val g1: Color, val g2: Color, val paper: Color, val m: Color,
)

private fun hex(v: Long) = Color(0xFF000000 or v)

val SandPal = Pal(false, hex(0xece3d0), hex(0xf7f1e3), hex(0xefe7d3), hex(0xe6dcc4), hex(0xe1d6bd), hex(0xdbcdae), hex(0xd6c9ab),
    hex(0x2b2619), hex(0x5c533d), hex(0x0369a1), hex(0x035a87), hex(0xfbbf24), hex(0x276038), hex(0x764b06), hex(0x1d2b4f),
    hex(0x8fb8d0), hex(0xbcd3e0), hex(0xfbf7ee), hex(0x2C9ED6))
val DarkPal = Pal(true, hex(0x131316), hex(0x1c1c1f), hex(0x19191c), hex(0x19191c), hex(0x2c2c31), hex(0x2c3a46), hex(0x303035),
    hex(0xe4dccb), hex(0xa29c90), hex(0x2C9ED6), hex(0x5bb6e3), hex(0xfbbf24), hex(0x30d158), hex(0xff9f0a), hex(0xe4dccb),
    hex(0x3f5866), hex(0x2f3e48), hex(0x1c1c1f), hex(0x2C9ED6))

val LocalPal = staticCompositionLocalOf { SandPal }

/** Toucher sans effet d'onde : l'e-paper n'anime rien. */
fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
}

@Composable
fun Txt(
    s: String, size: TextUnit = 18.sp, color: Color = LocalPal.current.tx, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier,
    lineHeight: TextUnit = TextUnit.Unspecified, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, tabular: Boolean = false,
) = Text(
    s, modifier, color = color, fontSize = size, fontWeight = weight, lineHeight = if (lineHeight == TextUnit.Unspecified) size * 1.35f else lineHeight,
    textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(fontFeatureSettings = if (tabular) "tnum" else null),
)

enum class Kind { PRI, ACT, SEC }

@Composable
fun Btn(label: String, kind: Kind, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    val (bg, fg) = when (kind) { Kind.PRI -> p.acc to Color.White; Kind.ACT -> p.act to Color(0xFF2b2619); Kind.SEC -> p.ctl to p.tx }
    Box(
        modifier.height(62.dp).clip(RoundedCornerShape(14.dp)).background(if (enabled) bg else p.ctl).tap(enabled, onClick).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, 19.sp, if (enabled) fg else p.mu, FontWeight.SemiBold, lineHeight = 19.sp, maxLines = 1, align = TextAlign.Center) }
}

/** Écran de la tablette : barre de 68 dp, corps, pied de boutons. */
@Composable
fun Screen(
    title: String? = null, counter: String? = null, onBack: (() -> Unit)? = null, brand: Boolean = false, onMenu: (() -> Unit)? = null,
    extra: @Composable RowScope.() -> Unit = {}, foot: (@Composable RowScope.() -> Unit)? = null, scroll: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPal.current
    Column(Modifier.fillMaxSize().background(p.bg)) {
        Row(Modifier.fillMaxWidth().height(68.dp).background(p.surf).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (brand) {
                Row(Modifier.weight(1f)) {
                    Txt("m", 22.sp, p.m, FontWeight.ExtraBold); Txt("PLUME", 22.sp, p.tx, FontWeight.ExtraBold)
                }
                if (onMenu != null) Box(Modifier.size(48.dp).tap(onClick = onMenu), contentAlignment = Alignment.Center) { Txt("⋯", 22.sp, p.mu) }
            } else {
                if (onBack != null) Box(Modifier.width(28.dp).fillMaxHeight().tap(onClick = onBack), contentAlignment = Alignment.CenterStart) {
                    Txt("‹", 34.sp, p.mu, lineHeight = 34.sp)
                }
                Txt(title ?: "", 22.sp, p.tx, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
                extra()
                if (counter != null) Txt(counter, 18.sp, p.mu, tabular = true)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        val bodyMod = Modifier.weight(1f).fillMaxWidth().let { if (scroll) it.verticalScroll(rememberScrollState()) else it }
        Column(bodyMod.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = body)
        if (foot != null) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
            Row(Modifier.fillMaxWidth().background(p.surf).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), content = foot)
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, bg: Color = LocalPal.current.surf, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 16.dp, vertical = 14.dp), content = content)

@Composable
fun Seg(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.sunk).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (on) p.surf else Color.Transparent).tap { onSelect(i) }
                .padding(vertical = 9.dp, horizontal = 6.dp), contentAlignment = Alignment.Center) {
                Txt(o, 16.sp, if (on) p.tx else p.mu, if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** 0 neutre, 1 en cours, 2 acquis. */
@Composable
fun Chip(text: String, state: Int = 0) {
    val p = LocalPal.current
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (state == 1) p.sel else p.ctl).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Txt(text, 16.sp, if (state == 2) p.ok else p.tx, if (state != 0) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** Grille de valeurs 2 × n. */
@Composable
fun Kv(items: List<Triple<String, String, Color?>>) {
    val p = LocalPal.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (v, l, c) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(p.surf).padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Txt(v, 24.sp, c ?: p.tx, FontWeight.Bold, maxLines = 1, tabular = true)
                        Txt(l, 15.sp, p.mu, maxLines = 2)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun Step(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(p.surf).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt(label, 18.sp, modifier = Modifier.weight(1f), maxLines = 1)
        PmBtn("−", onMinus)
        Txt(value, 18.sp, weight = FontWeight.Bold, modifier = Modifier.width(96.dp), align = TextAlign.Center, maxLines = 1, tabular = true)
        PmBtn("+", onPlus)
    }
}

@Composable
private fun PmBtn(s: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(48.dp, 44.dp).clip(RoundedCornerShape(10.dp)).background(p.ctl).tap(onClick = onClick), contentAlignment = Alignment.Center) {
        Txt(s, 24.sp, weight = FontWeight.Bold, lineHeight = 24.sp)
    }
}

@Composable
fun Segs(done: List<Boolean>) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        done.forEach { Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (it) p.acc else p.ctl)) }
    }
}

@Composable
fun Badge(text: String, ok: Boolean) {
    val p = LocalPal.current
    Box(Modifier.size(34.dp).clip(CircleShape).background(if (ok) p.ok else p.ctl), contentAlignment = Alignment.Center) {
        Txt(text, 16.sp, if (ok) Color.White else p.tx, FontWeight.Bold, lineHeight = 16.sp)
    }
}

/** Planche : cases de caractères ; les cases écrites montrent l'encre. */
@Composable
fun Board(store: Store, items: List<Item>, cols: Int, current: Item?, onTap: (Item) -> Unit, boldCurrent: Boolean = false) {
    val p = LocalPal.current
    @Suppress("UNUSED_VARIABLE") val v = store.version
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { item ->
                    val cur = item === current
                    val trace = store.traces(item).firstOrNull { it != null && !it.empty }
                    Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(10.dp)).background(if (cur) p.sel else p.inset).tap { onTap(item) },
                        contentAlignment = Alignment.Center) {
                        if (trace != null) GlyphInk(trace, 30f, Modifier.fillMaxSize())
                        else Txt(item.label, 15.sp, if (cur && boldCurrent) p.tx else p.mu, if (cur && boldCurrent) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun Pb(fraction: Float) {
    val p = LocalPal.current
    Box(Modifier.size(70.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(p.ctl)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(p.acc))
    }
}

// ---- Encre dessinée par Compose (aperçus) ----

/** Un tracé centré dans sa boîte, à la taille d'une lettre de `fontSp` (hauteur d'x = demi-cadratin). */
@Composable
fun GlyphInk(trace: Trace, fontSp: Float, modifier: Modifier) {
    val p = LocalPal.current
    val fontPx = with(LocalDensity.current) { fontSp.sp.toPx() }
    Canvas(modifier) {
        val unit = fontPx * 0.5f / 6f
        val ox = size.width / 2 - (trace.minX + trace.maxX) / 2 * unit
        val mid = (trace.minY + trace.maxY) / 2
        val base = size.height / 2 - mid * unit
        ink(trace, ox, base, unit, p.ink)
    }
}

/** Chemin de chaque tracé, construit une fois (en mm), puis seulement mis à l'échelle : l'aperçu reste léger. */
private val inkCache = java.util.WeakHashMap<Trace, Pair<androidx.compose.ui.graphics.Path, Float>>()

fun DrawScope.ink(trace: Trace, ox: Float, base: Float, unit: Float, color: Color, nib: Float = Measure.NIB) {
    val (path, pm) = synchronized(inkCache) {
        inkCache.getOrPut(trace) {
            val pth = androidx.compose.ui.graphics.Path()
            trace.strokes.forEach { s ->
                if (s.n == 0) return@forEach
                pth.moveTo(s.x(0), s.y(0))
                if (s.n == 1) pth.lineTo(s.x(0) + 0.01f, s.y(0))
                for (i in 1 until s.n) pth.lineTo(s.x(i), s.y(i))
            }
            pth to (Measure.pressure(trace.strokes) ?: .5f)
        }
    }
    withTransform({ translate(ox, base); scale(unit, unit, Offset.Zero) }) {
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(Measure.inkWidth(nib, pm), cap = StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

fun DrawScope.guides(x1: Float, x2: Float, b: Float, u: Float, k: Float, p: Pal) {
    val dotted = PathEffect.dashPathEffect(floatArrayOf(2f * k, 5f * k))
    val dashed = PathEffect.dashPathEffect(floatArrayOf(8f * k, 6f * k))
    drawLine(p.g2, Offset(x1, b - 1.5f * u), Offset(x2, b - 1.5f * u), 1.2f * k, pathEffect = dotted)
    drawLine(p.g2, Offset(x1, b - u), Offset(x2, b - u), 1.5f * k, pathEffect = dashed)
    drawLine(p.g1, Offset(x1, b), Offset(x2, b), 2f * k)
    drawLine(p.g2, Offset(x1, b + u * 2f / 3f), Offset(x2, b + u * 2f / 3f), 1.2f * k, pathEffect = dotted)
}

fun DrawScope.label(s: String, x: Float, y: Float, sizePx: Float, color: Color, align: Paint.Align = Paint.Align.LEFT, bold: Boolean = false) =
    drawIntoCanvas {
        it.nativeCanvas.drawText(s, x, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb(); textSize = sizePx; textAlign = align; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        })
    }
