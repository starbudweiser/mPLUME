package fr.stephan.mplume

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp

/** Un caractère placé : son tracé (encre) ou, faute de tracé, le caractère en gris. */
private class Placed1(val x: Float, val line: Int, val trace: Trace?, val char: String)

private class LiveLayout(val items: List<Placed1>, val lines: Int, val unit: Float)

/**
 * La phrase témoin dessinée avec les tracés déjà saisis : la police en direct.
 * Tracés alternés : la n-ième occurrence d'un caractère prend le n-ième tracé.
 */
@Composable
fun LiveText(store: Store, text: String, sizeSp: Float, alternate: Boolean = true, lineHeight: Float = 1.1f) {
    val p = LocalPal.current
    val fontPx = with(LocalDensity.current) { sizeSp.sp.toPx() }
    val v = store.version
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxW = constraints.maxWidth.toFloat()
        val paint = remember(fontPx) { Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = fontPx } }
        val layout = remember(text, v, maxW, fontPx, alternate) { layout(store, text, fontPx, maxW, alternate, paint) }
        // Hauteur fixe pour une phrase donnée (une ligne de plus que le texte en caractères gris) : quand une lettre
        // manuscrite plus large remplace un caractère, la carte ne change pas de taille et la zone d'écriture ne bouge pas.
        // S'il faut plus de lignes, le dessin est réduit pour tenir.
        val reserve = remember(text, maxW, fontPx) { layout(null, text, fontPx, maxW, alternate, paint).lines + 1 }
        val lineH = fontPx * lineHeight
        val k = minOf(1f, reserve.toFloat() / layout.lines)
        Canvas(Modifier.fillMaxWidth().height(with(LocalDensity.current) { (lineH * reserve).toDp() })) {
            drawContext.transform.scale(k, k, androidx.compose.ui.geometry.Offset.Zero)
            paint.color = p.mu.copy(alpha = .55f).toArgb()
            layout.items.forEach { it ->
                val base = it.line * lineH + fontPx * 0.82f
                val t = it.trace
                if (t != null) ink(t, it.x - t.minX * layout.unit, base, layout.unit, p.ink)
                else drawIntoCanvas { c -> c.nativeCanvas.drawText(it.char, it.x, base, paint) }
            }
        }
    }
}

private fun layout(store: Store?, text: String, fontPx: Float, maxW: Float, alternate: Boolean, paint: Paint): LiveLayout {
    val unit = fontPx * 0.5f / 6f
    val gap = fontPx * 0.08f
    val space = fontPx * 0.3f
    val seen = HashMap<String, Int>()
    val pools = HashMap<String, List<Trace>>()
    class G(val w: Float, val trace: Trace?, val char: String)
    val words = text.split(' ').filter { it.isNotEmpty() }.map { w ->
        w.codePoints().toArray().map { cp ->
            val c = String(Character.toChars(cp))
            val pool = pools.getOrPut(c) { store?.pool(c) ?: emptyList() }
            if (pool.isEmpty()) G(paint.measureText(c), null, c)
            else {
                val n = seen[c] ?: 0; seen[c] = n + 1
                val t = if (alternate) pool[n % pool.size] else pool[0]
                G((t.maxX - t.minX) * unit + gap, t, c)
            }
        }
    }
    val out = mutableListOf<Placed1>()
    var x = 0f; var line = 0
    words.forEach { w ->
        val width = w.sumOf { it.w.toDouble() }.toFloat()
        if (x > 0 && x + width > maxW) { x = 0f; line++ }
        w.forEach { g -> out += Placed1(x, line, g.trace, g.char); x += g.w }
        x += space
    }
    return LiveLayout(out, line + 1, unit)
}
