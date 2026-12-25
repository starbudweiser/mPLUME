package fr.stephan.mplume

import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

/** Papier d'écriture : la vue Pad, posée dans un cadre arrondi. Géométrie en dp de maquette (largeur 560), mise à l'échelle. */
@Composable
fun PaperPad(modifier: Modifier, key: Any, strokes: List<Placed>, text: Boolean = false, paper: Color? = null, inkColor: Color? = null, weight: Float = 1f, onDown: () -> Unit = {},
             onStroke: (Int, Stroke) -> Unit, geo: (w: Int, h: Int, f: Float) -> Geo) {
    val p = LocalPal.current
    val desc = stringResource(R.string.pad_desc)
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(paper ?: p.paper).semantics { contentDescription = desc }) {
        AndroidView(factory = { Pad(it) }, modifier = Modifier.fillMaxSize(), update = { pad ->
            pad.contentDescription = desc
            pad.onStroke = onStroke; pad.onDown = onDown; pad.zoneIsText = text
            pad.set(key, (paper ?: p.paper).toArgb(), (inkColor ?: p.ink).toArgb(), weight, { w, h -> geo(w, h, w / 560f) }, strokes)
        })
    }
}

// ---------------- 1 · Accueil ----------------

@Composable
fun HomeScreen(app: App) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val target = app.continueTarget()
    val curItem = (target as? Scr.Cap)?.item
    val boardCh = curItem?.ch ?: (target as? Scr.End)?.ch ?: if (s.pen == null) Ch.LOWER else Ch.PUNCT
    val boardItems = Tpl.chapters.getValue(boardCh).filter { it.variant == 1 }
    Screen(brand = true, onMenu = { app.go(Scr.Settings) }, scroll = true,
        foot = { Btn(app.continueLabel(target), Kind.ACT, Modifier.weight(1f)) { app.go(target) } }) {
        Column {
            Txt(stringResource(R.string.home_title), 30.sp, weight = FontWeight.ExtraBold, lineHeight = 34.5.sp)
            Txt(stringResource(R.string.home_sub), 15.sp, p.mu, modifier = Modifier.padding(top = 6.dp))
        }
        Card {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Txt(stringResource(R.string.board_title, app.chName(boardCh).lowercase(app.locale)), 18.sp, weight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.weight(1f))
                Txt(stringResource(R.string.board_count, Tpl.all.count { s.done(it) }, Tpl.all.size), 15.sp, p.mu, tabular = true)
            }
            Board(s, boardItems, if (boardItems.size <= 27) 9 else 10, curItem, onTap = { item ->
                app.go(if (s.done(item)) Scr.Review(item, Scr.Home) else Scr.Cap(item))
            })
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val penDone = s.pen != null
            ChapRow(if (penDone) "✓" else "1", penDone, stringResource(R.string.ch_pen), if (penDone) 1f else 0f, if (penDone) "3/3" else "0/3", target == Scr.PenS) { app.go(Scr.PenS) }
            Tpl.chapters.keys.forEachIndexed { i, ch ->
                val n = s.doneIn(ch); val total = Tpl.chapters.getValue(ch).size
                ChapRow(if (n == total) "✓" else "${i + 2}", n == total, app.chName(ch), n / total.toFloat(), "$n/$total", curItem?.ch == ch) { app.openChapter(ch) }
            }
            val t = s.textCount
            ChapRow(if (t == 8) "✓" else "7", t == 8, stringResource(R.string.ch_text), t / 8f, "$t/8", target is Scr.TextS) { app.openText() }
        }
        SignCard(app)
    }
}

@Composable
private fun ChapRow(badge: String, ok: Boolean, name: String, frac: Float, count: String, cur: Boolean, onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(if (cur) p.sel else p.surf).tap(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Badge(badge, ok)
        Txt(name, 18.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
        Pb(frac)
        Txt(count, 16.sp, p.mu, modifier = Modifier.width(64.dp), align = androidx.compose.ui.text.style.TextAlign.End, tabular = true, maxLines = 1)
    }
}

// ---------------- 2 · Votre stylo ----------------

fun stylusCaps(): Int {
    var r = 0
    for (id in InputDevice.getDeviceIds()) {
        val d = InputDevice.getDevice(id) ?: continue
        if (!d.supportsSource(InputDevice.SOURCE_STYLUS)) continue
        val pressure = d.getMotionRange(MotionEvent.AXIS_PRESSURE) != null
        val tilt = d.getMotionRange(MotionEvent.AXIS_TILT) != null
        r = maxOf(r, if (pressure && tilt) 2 else if (pressure) 1 else 0)
    }
    return r
}

@Composable
fun PenScreen(app: App) {
    val s = app.store
    val p = LocalPal.current
    var strokes by remember { mutableStateOf(listOf<Stroke>()) }
    val caps = remember { stylusCaps() }
    val pm = Measure.pressure(strokes)
    val tilt = Measure.tilt(strokes)
    val xh = Measure.xHeight(strokes.drop(2))
    val width = pm?.let { Measure.inkWidth(Measure.NIB, it) }
    Screen(stringResource(R.string.pen_title), "1 / 1", onBack = { app.go(Scr.Home) }, foot = {
        Btn(stringResource(R.string.restart), Kind.SEC) { strokes = emptyList() }
        Btn(stringResource(R.string.pen_done), Kind.PRI, Modifier.weight(1f), enabled = strokes.size >= 3) {
            s.savePen(Pen(width ?: Measure.NIB, pm ?: .5f, xh ?: 6f, tilt ?: 0f))
            app.go(app.continueTarget())
        }
    }) {
        Txt(stringResource(R.string.pen_big), 30.sp, weight = FontWeight.ExtraBold, lineHeight = 34.5.sp)
        Txt(stringResource(R.string.pen_sub), 15.sp, p.mu, modifier = Modifier.offset(y = (-6).dp))
        Chips {
            val labels = listOf(R.string.pen_s1, R.string.pen_s2, R.string.pen_s3).map { stringResource(it) }
            labels.forEachIndexed { i, l ->
                val done = i < 2 && strokes.size > i
                val on = minOf(strokes.size, 2) == i
                Chip(if (done) "✓ $l" else l, if (done) 2 else if (on) 1 else 0)
            }
        }
        PaperPad(Modifier.height(330.dp), "pen-${p.dark}", strokes.map { Placed(0, it) }, onStroke = { _, st -> strokes = strokes + st }) { _, h, f ->
            Geo(listOf(Zone(0f, 0f, 560f * f, h.toFloat(), 40f * f, 250f * f, 60f * f / 6f))) { c ->
                Pad.guides(c, 40f * f, 540f * f, 250f * f, 60f * f, f, p.g1.toArgb(), p.g2.toArgb(), 1, p.mu.toArgb())
            }
        }
        Kv(listOf(
            Triple(width?.let { app.mm(it) } ?: "—", stringResource(R.string.pen_width), null),
            Triple(pm?.let { app.pct(it) } ?: "—", stringResource(R.string.pen_pressure), null),
            Triple(tilt?.let { app.deg(it) } ?: "—", stringResource(R.string.pen_tilt), null),
            Triple(xh?.let { app.mm(it) } ?: "—", stringResource(R.string.pen_xh), null),
        ))
        when (caps) {
            2 -> Txt(stringResource(R.string.pen_ok), 15.sp, p.ok, FontWeight.SemiBold)
            1 -> Txt(stringResource(R.string.pen_notilt), 15.sp, p.ok, FontWeight.SemiBold)
            else -> Txt(stringResource(R.string.pen_none), 15.sp, p.warn, FontWeight.SemiBold)
        }
    }
}

// ---------------- 3 · Saisie (A « Cahier », B « Planche ») ----------------

@Composable
fun CaptureScreen(app: App, item: Item) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val list = Tpl.chapters.getValue(item.ch)
    val next = app.nextItem(item)
    val goNext = { app.go(if (next != null) Scr.Cap(next) else Scr.End(item.ch)) }
    val nextLabel = if (next != null) stringResource(R.string.next_item, next.label) else stringResource(R.string.finish)
    val modeA = s.mode == "A"
    val traces = s.traces(item)
    var slot by remember(item.key) { mutableIntStateOf((0..2).firstOrNull { traces[it] == null } ?: 0) }
    val undo = remember(item.key) { mutableStateListOf<Int>() }
    fun erase(only: Int?) {
        val sl = only ?: undo.removeLastOrNull() ?: (2 downTo 0).firstOrNull { s.traces(item)[it] != null } ?: return
        if (!s.removeLast(item, sl) && only == null) erase(null)
    }
    Screen(app.chName(item.ch), "${list.indexOf(item) + 1} / ${list.size}", onBack = { app.go(Scr.Home) }, extra = {
        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(p.ctl).tap { s.chooseMode(if (modeA) "B" else "A") }.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Txt(stringResource(if (modeA) R.string.view_board else R.string.view_book), 16.sp, maxLines = 1)
        }
    }, foot = {
        Btn(stringResource(R.string.undo), Kind.SEC) { erase(if (modeA) null else slot) }
        if (modeA) {
            Btn(stringResource(R.string.skip), Kind.SEC) { goNext() }
            Btn(nextLabel, Kind.PRI, Modifier.weight(1f), enabled = s.done(item)) { goNext() }
        } else {
            if (slot < 2) Btn(stringResource(R.string.next_trace), Kind.PRI, Modifier.weight(1f)) { slot++ }
            else Btn(nextLabel, Kind.PRI, Modifier.weight(1f)) { goNext() }
        }
    }) {
        if (modeA) Cahier(app, item, undo) else Planche(app, item, list, slot) { slot = it }
    }
}

@Composable
private fun ColumnScope.Cahier(app: App, item: Item, undo: MutableList<Int>) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val list = Tpl.chapters.getValue(item.ch)
    val traces = s.traces(item)
    var lastSlot by remember(item.key) { mutableIntStateOf(-1) }
    var lastAt by remember(item.key) { mutableLongStateOf(0L) }
    var idle by remember(item.key) { mutableStateOf(true) }
    LaunchedEffect(lastAt) { if (lastAt > 0) { delay(1000); idle = true } }
    val firstEmpty = (0..2).firstOrNull { traces[it] == null } ?: -1
    val cur = if (!idle && lastSlot >= 0) lastSlot else firstEmpty

    Segs(list.map { s.done(it) })
    Card {
        Txt(stringResource(R.string.live_title), 15.sp, p.mu, modifier = Modifier.padding(bottom = 4.dp))
        LiveText(s, Tpl.witness(item.ch, app.lang), 34f)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(86.dp).clip(RoundedCornerShape(16.dp)).background(p.sel), contentAlignment = Alignment.Center) {
            Txt(item.char, 54.sp, weight = FontWeight.SemiBold, lineHeight = 54.sp, maxLines = 1)
        }
        Column {
            Txt(app.instruction(item), 22.sp, weight = FontWeight.Bold)
            Txt(app.hint(item), 15.sp, p.mu)
        }
    }
    val labels = (0..2).map { i ->
        when {
            i == cur -> stringResource(R.string.cell_yours, i + 1)
            traces[i] != null -> stringResource(R.string.cell_done, i + 1)
            else -> "${i + 1}"
        }
    }
    val placed = (0..2).flatMap { i -> traces[i]?.strokes?.map { Placed(i, it) } ?: emptyList() }
    PaperPad(Modifier.height(330.dp), "a-${item.key}-$cur-${labels.joinToString()}-${p.dark}", placed,
        onDown = { idle = false },
        onStroke = { z, st -> s.addStroke(item, z, st); undo.add(z); lastSlot = z; lastAt = System.currentTimeMillis(); idle = false }) { _, h, f ->
        val zones = listOf(0f to 208f, 208f to 376f, 376f to 560f).mapIndexed { i, (a, b) ->
            Zone(a * f, 0f, b * f, h.toFloat(), (if (i == 0) 40f else a) * f, 225f * f, 70f * f / 6f)
        }
        Geo(zones) { c ->
            Pad.guides(c, 40f * f, 544f * f, 225f * f, 70f * f, f, p.g1.toArgb(), p.g2.toArgb(), 1, p.mu.toArgb())
            val sep = android.graphics.Paint().apply { color = p.g2.toArgb(); strokeWidth = 1.5f * f }
            c.drawLine(208f * f, 60f * f, 208f * f, 290f * f, sep); c.drawLine(376f * f, 60f * f, 376f * f, 290f * f, sep)
            listOf(124f, 292f, 460f).forEachIndexed { i, x ->
                val t = Pad.label(f, (if (i == cur) p.acct else p.mu).toArgb(), i == cur).apply { textAlign = android.graphics.Paint.Align.CENTER }
                c.drawText(labels[i], x * f, 316f * f, t)
            }
        }
    }
    val all = traces.filterNotNull().flatMap { it.strokes }
    val heights = traces.filterNotNull().filter { !it.empty }.map { -it.minY }.sorted()
    val h = heights.getOrNull(heights.size / 2)
    val xLetter = item.ch == Ch.LOWER && item.char in "acemnorsuvwxz".map { it.toString() }
    Txt(stringResource(if (xLetter) R.string.measured else R.string.measured_h, h?.let { app.mm(it) } ?: "—",
        Measure.slant(all)?.let { app.deg(it) } ?: "—", Measure.pressure(all)?.let { app.pct(it) } ?: "—") + "\n" + stringResource(R.string.lift_hint),
        15.sp, p.mu)
}

@Composable
private fun ColumnScope.Planche(app: App, item: Item, list: List<Item>, slot: Int, onSlot: (Int) -> Unit) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    Board(s, list, 10, item, { app.go(Scr.Cap(it)) }, boldCurrent = true)
    Seg((1..3).map { stringResource(R.string.trace_n, it) }, slot, onSlot)
    val trace = s.traces(item)[slot]
    val title = stringResource(R.string.trace_label, item.label, slot + 1)
    PaperPad(Modifier.weight(1f).heightIn(min = 240.dp), "b-${item.key}-$slot-${p.dark}", trace?.strokes?.map { Placed(0, it) } ?: emptyList(),
        onStroke = { _, st -> s.addStroke(item, slot, st) }) { w, h, f ->
        val u = minOf(100f * f, h * 0.24f); val base = h * 0.69f
        Geo(listOf(Zone(0f, 0f, w.toFloat(), h.toFloat(), 40f * f, base, u / 6f))) { c ->
            Pad.guides(c, 40f * f, 544f * f, base, u, f, p.g1.toArgb(), p.g2.toArgb(), 1, p.mu.toArgb())
            c.drawText(title, 20f * f, 40f * f, Pad.label(f, p.mu.toArgb(), size = 16f))
        }
    }
    Txt(stringResource(R.string.board_hint), 15.sp, p.mu)
}
