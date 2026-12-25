package fr.stephan.mplume

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------- 4 · Fin de chapitre ----------------

@Composable
fun EndScreen(app: App, ch: Ch) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val list = Tpl.chapters.getValue(ch)
    var alternate by remember { mutableIntStateOf(0) }
    val review = Measure.toReview(s, list)
    val traces = list.flatMap { s.traces(it).filterNotNull().filter { t -> !t.empty } }
    val chars = review.map { it.label }.distinct()
    val nextCh = Ch.entries.getOrNull(ch.ordinal + 1)
    Screen(app.chName(ch), "${s.doneIn(ch)} / ${list.size}", onBack = { app.go(Scr.Home) }, scroll = true, foot = {
        if (chars.isNotEmpty()) Btn(stringResource(R.string.review_btn, app.joinAnd(chars.take(3))), Kind.SEC) { app.go(Scr.Review(review.first(), Scr.End(ch))) }
        Btn(stringResource(app.toNext(nextCh)), Kind.PRI, Modifier.weight(1f)) { if (nextCh != null) app.openChapter(nextCh) else app.openText() }
    }) {
        Txt(stringResource(R.string.end_big, app.chName(ch)), 30.sp, weight = FontWeight.ExtraBold, lineHeight = 34.5.sp)
        Card(bg = p.paper) { LiveText(s, Tpl.witness(ch, app.lang), 40f, alternate == 0, 1.3f) }
        Seg(listOf(stringResource(R.string.alt_traces), stringResource(R.string.first_trace)), alternate) { alternate = it }
        Kv(listOf(
            Triple("${s.doneIn(ch)}", stringResource(if (ch == Ch.LOWER || ch == Ch.UPPER) R.string.end_letters else R.string.end_chars), null),
            Triple("${traces.size}", stringResource(R.string.end_traces), null),
            Triple(Measure.slant(traces.flatMap { it.strokes })?.let { app.deg(it) } ?: "—", stringResource(R.string.end_slant), null),
            if (chars.isEmpty()) Triple("0", stringResource(R.string.end_noreview), null)
            else Triple("${chars.size}", stringResource(R.string.end_review, chars.joinToString(", ")), p.warn),
        ))
        Txt(stringResource(R.string.end_ask), 22.sp, weight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------------- 5 · Texte de liaison ----------------

const val ROW_MM = 524f / 9f   // largeur d'une ligne de guides, en mm du gabarit (hauteur d'x 4 mm = 36 dp)

@Composable
fun TextScreen(app: App, i: Int) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val entry = s.texts[i]
    val model: String? = if (entry != null) entry.model else Tpl.models(app.lang)[i]
    val strokes = entry?.strokes ?: emptyList()
    val rows = entry?.rows ?: emptyList()
    val progress = if (strokes.isEmpty()) 0f else (strokes.maxOf { it.maxX }) / app.textAdvance(i)
    val next = ((i + 1 until 8) + (0 until i)).firstOrNull { !s.textDone(it) }
    Screen(stringResource(R.string.text_title), "${i + 1} / 8", onBack = { app.go(Scr.Home) }, scroll = true, foot = {
        Btn(stringResource(R.string.undo_word), Kind.SEC, enabled = strokes.isNotEmpty()) {
            val e = entry ?: return@Btn
            val drop = Measure.lastWord(e)
            s.setText(i, TextEntry(e.model, e.strokes.filterIndexed { k, _ -> k !in drop }, e.rows.filterIndexed { k, _ -> k !in drop }))
        }
        Btn(stringResource(if (next != null) R.string.next_sentence else R.string.finish), Kind.PRI, Modifier.weight(1f)) {
            app.go(if (next != null) Scr.TextS(next) else Scr.Send)
        }
    }) {
        Card {
            if (model == null) Txt(stringResource(R.string.text_free), 24.sp, lineHeight = 32.4.sp)
            else SentenceLine(model, if (strokes.isEmpty()) 0f else progress)
        }
        PaperPad(Modifier.height(360.dp), "t-$i-${p.dark}", strokes.mapIndexed { k, st -> Placed(rows.getOrElse(k) { 0 }, st) }, text = true,
            onStroke = { z0, st0 ->
                val e = s.texts[i]
                val (z, st) = Measure.rerow(z0, st0)
                s.setText(i, TextEntry(e?.model ?: model, (e?.strokes ?: emptyList()) + st, (e?.rows ?: emptyList()) + z))
            }) { w, _, f ->
            val bases = listOf(95f, 210f, 325f); val bands = listOf(0f to 152f, 152f to 267f, 267f to 10000f)
            Geo(bases.indices.map { r -> Zone(0f, bands[r].first * f, w.toFloat(), bands[r].second * f, 20f * f, bases[r] * f, 36f * f / 4f, r * ROW_MM) }) { c ->
                bases.forEach { b -> Pad.guides(c, 20f * f, 544f * f, b * f, 36f * f, f, p.g1.toArgb(), p.g2.toArgb()) }
            }
        }
        val target = remember(app.lang) { Tpl.pairs(app.lang) }
        val learned = app.learnedPairs(i, progress)
        Card {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Txt(stringResource(R.string.pairs_title), 18.sp, weight = FontWeight.Bold)
                Txt(stringResource(R.string.pairs_count, target.count { it in learned }, target.size), 15.sp, p.mu, tabular = true)
            }
            val cur = model?.let { m ->
                val start = progress.toInt().coerceAtLeast(1)
                (start until m.length).map { k -> k to Tpl.bigrams(m.substring(k - 1, k + 1), 2) }.firstOrNull { (_, b) -> b.isNotEmpty() && b[0] in target && b[0] !in learned }?.second?.get(0)
            }
            Chips {
                target.filter { it in learned }.takeLast(7).forEach { Chip(it, 2) }
                if (cur != null) Chip(stringResource(R.string.pair_now, cur), 1)
                target.filter { it !in learned && it != cur }.take(4).forEach { Chip(it, 0) }
            }
        }
        val gaps = (0 until 8).mapNotNull { s.texts[it] }.flatMap { Measure.wordGaps(it) }.sorted()
        Kv(listOf(
            Triple(gaps.getOrNull(gaps.size / 2)?.let { app.mm(it) } ?: "—", stringResource(R.string.word_space), null),
            Triple(Measure.slant((0 until 8).mapNotNull { s.texts[it] }.flatMap { it.strokes })?.let { app.deg(it) } ?: "—", stringResource(R.string.text_slant), null),
        ))
    }
}

/** La phrase modèle : mots déjà écrits en vert, mot en cours souligné. */
@Composable
private fun SentenceLine(model: String, progress: Float) {
    val p = LocalPal.current
    val words = Regex("\\S+").findAll(model).map { it.range }.toList()
    val curIdx = words.indexOfFirst { it.last + 1 > progress - 0.5f }
    val text = buildAnnotatedString {
        var at = 0
        words.forEachIndexed { k, r ->
            append(model.substring(at, r.first))
            if (k < curIdx || curIdx < 0) withStyle(SpanStyle(color = p.ok)) { append(model.substring(r.first, r.last + 1)) }
            else append(model.substring(r.first, r.last + 1))
            at = r.last + 1
        }
        append(model.substring(at))
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cur = words.getOrNull(curIdx)
    Text(text, color = p.tx, fontSize = 24.sp, lineHeight = 32.4.sp, onTextLayout = { layout = it }, modifier = Modifier.drawBehind {
        val l = layout ?: return@drawBehind
        if (cur == null) return@drawBehind
        cur.groupBy { l.getLineForOffset(it) }.forEach { (line, idx) ->
            val left = idx.minOf { l.getBoundingBox(it).left }; val right = idx.maxOf { l.getBoundingBox(it).right }
            drawRect(p.acc, Offset(left, l.getLineBaseline(line) + 5.dp.toPx()), Size(right - left, 3.dp.toPx()))
        }
    })
}

// ---------------- 6 · Revoir une lettre ----------------

@Composable
fun ReviewScreen(app: App, item: Item, back: Scr) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val traces = s.traces(item)
    var chosen by remember(item.key) { mutableIntStateOf((0..2).firstOrNull { traces[it] != null } ?: 0) }
    var outline by remember { mutableIntStateOf(1) }
    var dBase by remember(item.key, chosen) { mutableFloatStateOf(0f) }
    var scale by remember(item.key, chosen) { mutableIntStateOf(100) }
    var approach by remember(item.key, chosen) { mutableFloatStateOf(0.6f) }
    val src = traces[chosen]
    val adjusted = src?.let { t -> Trace(t.strokes.map { it.moved(t.minX, scale / 100f, approach, dBase) }) }
    Screen(stringResource(R.string.review_title, item.char), stringResource(R.string.traces_count, s.count(item)), onBack = { app.go(back) }, foot = {
        Btn(stringResource(R.string.redo), Kind.SEC) { s.setTrace(item, chosen, null); if (s.mode == "A") app.go(Scr.Cap(item)) else app.go(Scr.Cap(item)) }
        Btn(stringResource(R.string.delete), Kind.SEC, enabled = src != null) { s.setTrace(item, chosen, null) }
        Btn(stringResource(R.string.keep), Kind.PRI, Modifier.weight(1f)) {
            if (adjusted != null) s.setTrace(item, chosen, adjusted)
            app.go(back)
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (0..2).forEach { k ->
                val t = traces[k]
                val flag = Measure.flag(item, t)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (k == chosen) p.sel else p.surf).tap { chosen = k }.padding(6.dp)) {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(166f / 150f)) {
                        val f = size.width / 166f
                        guides(8f * f, 158f * f, 108f * f, 34f * f, f, p)
                        if (t != null) { val unit = 34f * f / 6f; ink(t, 83f * f - (t.minX + t.maxX) / 2 * unit, 108f * f, unit, p.ink) }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Txt(stringResource(R.string.trace_n, k + 1), 15.sp, maxLines = 1)
                        val (label, color) = when {
                            t == null -> stringResource(R.string.st_empty) to p.mu
                            k == chosen -> stringResource(R.string.st_chosen) to p.tx
                            flag == Measure.Flag.OK -> "✓" to p.ok
                            else -> app.flagLabel(flag) to p.warn
                        }
                        Txt(label, 15.sp, color, FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        Seg(listOf(stringResource(R.string.ink), stringResource(R.string.outline)), outline) { outline = it }
        val adv = adjusted?.let { (it.maxX + approach) / 12f }
        val advLabel = adv?.let { stringResource(R.string.advance, app.num(it, 2)) } ?: ""
        Canvas(Modifier.fillMaxWidth().aspectRatio(560f / 270f).clip(RoundedCornerShape(16.dp)).background(p.paper)) {
            val f = size.width / 560f
            guides(56f * f, 530f * f, 200f * f, 80f * f, f, p)
            label("x", 48f * f, 125f * f, 13f * f, p.mu, android.graphics.Paint.Align.RIGHT)
            label("base", 48f * f, 205f * f, 13f * f, p.mu, android.graphics.Paint.Align.RIGHT)
            val t = adjusted ?: return@Canvas
            val unit = 80f * f / 6f
            val right = t.maxX + approach
            val ox = 280f * f - right / 2 * unit
            if (outline == 1) {
                ink(t, ox, 200f * f, unit, p.acc, Measure.NIB + 2.5f * 2 * f / unit)
                ink(t, ox, 200f * f, unit, p.paper, Measure.NIB)
                val dash = PathEffect.dashPathEffect(floatArrayOf(4f * f, 5f * f))
                listOf(0f, right).forEach { x -> drawLine(p.acc, Offset(ox + x * unit, 40f * f), Offset(ox + x * unit, 240f * f), 1.5f * f, pathEffect = dash) }
                label(advLabel, 281f * f, 256f * f, 13f * f, p.mu, android.graphics.Paint.Align.CENTER)
            } else ink(t, ox, 200f * f, unit, p.ink)
        }
        Step(stringResource(R.string.baseline), app.signedMm(dBase), { dBase -= 0.1f }, { dBase += 0.1f })
        Step(stringResource(R.string.size), app.pctInt(scale), { scale = (scale - 5).coerceAtLeast(50) }, { scale = (scale + 5).coerceAtMost(200) })
        Step(stringResource(R.string.approach), app.mm(approach), { approach = (approach - 0.1f).coerceAtLeast(0f) }, { approach = (approach + 0.1f).coerceAtMost(5f) })
    }
}

// ---------------- 7 · Envoyer ----------------

@Composable
fun SendScreen(app: App) {
    val s = app.store
    @Suppress("UNUSED_VARIABLE") val v = s.version
    val p = LocalPal.current
    val def = stringResource(R.string.default_name)
    var name by remember { mutableStateOf(s.name.ifBlank { def }) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val written = Tpl.all.filter { s.done(it) }
    val tracesN = written.sumOf { s.count(it) }
    val any = written.isNotEmpty() || s.textCount > 0
    Screen(stringResource(R.string.send_title), null, onBack = { app.go(Scr.Home) }, scroll = true) {
        Txt(stringResource(R.string.send_big), 30.sp, weight = FontWeight.ExtraBold, lineHeight = 34.5.sp)
        Kv(listOf(
            Triple("${written.size}", stringResource(R.string.send_chars), null),
            Triple(if (written.isEmpty()) "0" else app.num(tracesN / written.size.toFloat(), if (tracesN % written.size == 0) 0 else 1), stringResource(R.string.send_per), null),
            Triple("${app.learnedPairs(-1, 0f).count { it in Tpl.pairs(app.lang) }}", stringResource(R.string.send_pairs), null),
            Triple("${s.textCount}", stringResource(R.string.send_lines), null),
        ))
        Column {
            Txt(stringResource(R.string.font_name), 15.sp, p.mu, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            BasicTextField(name, { name = it.take(60); s.saveName(name) }, singleLine = true, textStyle = TextStyle(color = p.tx, fontSize = 20.sp),
                cursorBrush = SolidColor(p.acc),
                modifier = Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(p.sunk).padding(horizontal = 16.dp),
                decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { inner() } })
        }
        MacCard(app, name.ifBlank { def }, any || s.signed)
        FontCard(app, name.ifBlank { def }, any)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn(stringResource(R.string.save_file), Kind.SEC, Modifier.weight(1f), enabled = any) {
                app.export(name.ifBlank { def }, share = false) { ok, msg -> status = ok to msg }
            }
            Btn(stringResource(R.string.share), Kind.SEC, Modifier.weight(1f), enabled = any) {
                app.export(name.ifBlank { def }, share = true) { ok, msg -> if (!ok) status = false to msg }
            }
        }
        status?.let { (ok, msg) -> Txt(msg, 15.sp, if (ok) p.ok else p.warn, FontWeight.SemiBold) }
        if (!any) Txt(stringResource(R.string.nothing), 15.sp, p.warn, FontWeight.SemiBold)
        Txt(stringResource(R.string.send_note), 15.sp, p.mu)
    }
}

// ---------------- Réglages ----------------

@Composable
fun SettingsScreen(app: App) {
    val s = app.store
    val p = LocalPal.current
    val langs = listOf("fr", "en", "es", "it")
    Screen(stringResource(R.string.settings), null, onBack = { app.go(Scr.Home) }, scroll = true) {
        Txt(stringResource(R.string.lang), 15.sp, p.mu)
        Seg(listOf("Français", "English", "Español", "Italiano"), langs.indexOf(app.lang)) { app.setLang(langs[it]) }
        Txt(stringResource(R.string.theme), 15.sp, p.mu)
        Seg(listOf(stringResource(R.string.sand), stringResource(R.string.dark)), if (s.theme == "dark") 1 else 0) { s.chooseTheme(if (it == 1) "dark" else "sand") }
        Txt(stringResource(R.string.view), 15.sp, p.mu)
        Seg(listOf(stringResource(R.string.view_book), stringResource(R.string.view_board)), if (s.mode == "B") 1 else 0) { s.chooseMode(if (it == 1) "B" else "A") }
        Btn(stringResource(R.string.send_menu), Kind.PRI, Modifier.fillMaxWidth()) { app.go(Scr.Send) }
        ResetCard(app)
        Card {
            Txt(stringResource(R.string.about, app.version), 15.sp, p.mu)
            Txt(stringResource(R.string.support), 16.sp, p.acct, FontWeight.SemiBold, Modifier.padding(top = 10.dp).tap {
                runCatching { app.act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sponsors/starbudweiser"))) }
            })
        }
    }
}

/** Tout effacer pour recommencer, avec une confirmation sur place. */
@Composable
private fun ResetCard(app: App) {
    val p = LocalPal.current
    var asking by remember { mutableStateOf(false) }
    Card {
        Txt(stringResource(R.string.reset_title), 20.sp, weight = FontWeight.Bold)
        Txt(stringResource(R.string.reset_sub), 15.sp, p.mu, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        if (!asking) Btn(stringResource(R.string.reset_btn), Kind.SEC) { asking = true }
        else {
            Txt(stringResource(R.string.reset_ask), 16.sp, p.warn, FontWeight.SemiBold, Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Btn(stringResource(R.string.cancel), Kind.PRI, Modifier.weight(1f)) { asking = false }
                Btn(stringResource(R.string.reset_yes), Kind.SEC) { app.store.reset(); asking = false; app.go(Scr.Home) }
            }
        }
    }
}

/** Police fabriquée sur la tablette, sans le Mac : TTF, OTF ou WOFF, avec un aperçu chargé depuis le fichier produit. */
@Composable
private fun FontCard(app: App, name: String, any: Boolean) {
    val p = LocalPal.current
    val formats = FontFile.Format.entries
    var format by remember { mutableIntStateOf(app.store.prefs.getInt("format", 0)) }
    var harmo by remember { mutableStateOf(app.store.prefs.getBoolean("harmo", true)) }
    var link by remember { mutableStateOf(app.store.prefs.getBoolean("liaisons", true)) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var typeface by remember { mutableStateOf<android.graphics.Typeface?>(null) }
    val making = stringResource(R.string.font_making)
    fun start() { busy = true; status = true to making }
    val finish = { ok: Boolean, msg: String, tf: android.graphics.Typeface? -> busy = false; status = ok to msg; if (tf != null) typeface = tf }
    fun run(share: Boolean) { start(); app.makeFont(name, formats[format], share, harmo, link, finish) }
    Card {
        Txt(stringResource(R.string.font_here), 20.sp, weight = FontWeight.Bold)
        Txt(stringResource(R.string.font_here_sub), 15.sp, p.mu, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        Seg(formats.map { it.ext.uppercase() }, format) { format = it; app.store.prefs.edit().putInt("format", it).apply() }
        Txt(stringResource(R.string.harmo_title), 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
        Txt(stringResource(R.string.harmo_sub), 14.sp, p.mu, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        Seg(listOf(stringResource(R.string.harmo_on), stringResource(R.string.harmo_off)), if (harmo) 0 else 1) {
            harmo = it == 0; app.store.prefs.edit().putBoolean("harmo", harmo).apply()
        }
        Txt(stringResource(R.string.link_title), 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
        Txt(stringResource(R.string.link_sub), 14.sp, p.mu, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        Seg(listOf(stringResource(R.string.link_on), stringResource(R.string.link_off)), if (link) 0 else 1) {
            link = it == 0; app.store.prefs.edit().putBoolean("liaisons", link).apply()
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn(stringResource(R.string.make_font), Kind.PRI, Modifier.weight(1f), enabled = any && !busy) { run(false) }
            Btn(stringResource(R.string.share_font), Kind.SEC, enabled = any && !busy) { run(true) }
        }
        Btn(stringResource(R.string.link_font), Kind.SEC, Modifier.padding(top = 10.dp).fillMaxWidth(), enabled = !busy) {
            app.act.pickFont { uri -> start(); app.linkFont(uri, formats[format], finish) }
        }
        Txt(stringResource(R.string.link_font_sub), 14.sp, p.mu, modifier = Modifier.padding(top = 6.dp))
        status?.let { (ok, msg) -> Txt(msg, 15.sp, if (ok) (if (busy) p.mu else p.ok) else p.warn, FontWeight.SemiBold, Modifier.padding(top = 10.dp)) }
        typeface?.let { tf ->
            Txt(stringResource(R.string.font_preview), 15.sp, p.mu, modifier = Modifier.padding(top = 10.dp))
            Text(Tpl.witness(Ch.LOWER, app.lang) + " " + Tpl.witness(Ch.UPPER, app.lang) + " 0123456789", color = p.ink, fontSize = 30.sp, lineHeight = 38.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily(tf))
        }
    }
}

/** Envoi au Mac : jumelage par code (une fois), puis envoi par le Wi-Fi local ou le Bluetooth. */
@Composable
private fun MacCard(app: App, name: String, any: Boolean) {
    val p = LocalPal.current
    val ph = app.phase
    var typed by remember { mutableStateOf("") }
    fun via(v: String) = app.act.getString(if (v == "bluetooth") R.string.via_ble else R.string.via_wifi)
    Card {
        Txt(stringResource(R.string.to_mac), 20.sp, weight = FontWeight.Bold)
        val line = when {
            ph is App.Phase.Searching -> stringResource(if (ph.via == "bluetooth") R.string.searching_ble else R.string.searching_wifi)
            ph is App.Phase.Code -> stringResource(R.string.found_code, via(ph.pairing.pipe.via), ph.pairing.mac)
            ph is App.Phase.Sending -> stringResource(R.string.sending, via(ph.via))
            ph is App.Phase.Approve -> stringResource(R.string.pair_approve, ph.mac)
            app.pairedMac != null -> stringResource(R.string.paired_with, app.pairedMac!!)
            else -> stringResource(R.string.mac_unpaired)
        }
        Txt(line, 15.sp, p.mu, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        if (ph is App.Phase.Code) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(typed, { typed = it.filter { c -> c.isDigit() }.take(4) }, singleLine = true,
                    textStyle = TextStyle(color = p.tx, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    cursorBrush = SolidColor(p.acc),
                    modifier = Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(12.dp)).background(p.sunk).padding(horizontal = 16.dp),
                    decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { inner() } })
                Btn(stringResource(R.string.validate), Kind.PRI, enabled = typed.length == 4) { app.confirm(ph.pairing, typed) }
            }
            if (ph.wrong) Txt(stringResource(R.string.code_wrong), 15.sp, p.warn, FontWeight.SemiBold, Modifier.padding(top = 8.dp))
            Txt(stringResource(R.string.cancel), 16.sp, p.acct, FontWeight.SemiBold, Modifier.padding(top = 10.dp).tap { typed = ""; app.cancelPairing() })
        } else {
            val busy = ph is App.Phase.Searching || ph is App.Phase.Sending || ph is App.Phase.Approve
            if (app.pairedMac == null) Btn(stringResource(R.string.pair_btn), Kind.PRI, Modifier.fillMaxWidth(), enabled = !busy) { typed = ""; app.pair() }
            else Btn(stringResource(R.string.send_mac), Kind.PRI, Modifier.fillMaxWidth(), enabled = any && !busy) { app.sendToMac(name) }
            when (ph) {
                is App.Phase.Done -> Txt(stringResource(R.string.sent, ph.file), 15.sp, p.ok, FontWeight.SemiBold, Modifier.padding(top = 10.dp))
                is App.Phase.Failed -> Txt(ph.msg, 15.sp, p.warn, FontWeight.SemiBold, Modifier.padding(top = 10.dp))
                else -> {}
            }
            if (app.pairedMac != null && !busy) Txt(stringResource(R.string.forget), 15.sp, p.acct, modifier = Modifier.padding(top = 10.dp).tap { app.forgetMac() })
        }
    }
}
