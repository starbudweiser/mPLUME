package fr.stephan.mplume

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import java.util.Locale

sealed class Scr {
    data object Home : Scr()
    data object PenS : Scr()
    data class Cap(val item: Item) : Scr()
    data class End(val ch: Ch) : Scr()
    data class TextS(val i: Int) : Scr()
    data class Review(val item: Item, val back: Scr) : Scr()
    data object Send : Scr()
    data object SignS : Scr()
    data object Settings : Scr()
}

/** État de l'appli et petites aides partagées par les écrans. */
class App(val act: MainActivity, val store: Store) {
    var screen by mutableStateOf<Scr>(Scr.Home)
    val locale: Locale = act.resources.configuration.locales[0]
    val lang: String = locale.language.takeIf { it in listOf("fr", "en", "es", "it") } ?: "en"
    val version: String = runCatching { act.packageManager.getPackageInfo(act.packageName, 0).versionName ?: "" }.getOrDefault("")

    fun go(s: Scr) { screen = s }

    fun chName(ch: Ch) = act.getString(when (ch) {
        Ch.LOWER -> R.string.ch_lower; Ch.UPPER -> R.string.ch_upper; Ch.DIGITS -> R.string.ch_digits
        Ch.ACCENTS -> R.string.ch_accents; Ch.PUNCT -> R.string.ch_punct
    })

    fun toNext(ch: Ch?) = when (ch) {
        Ch.UPPER -> R.string.to_upper; Ch.DIGITS -> R.string.to_digits; Ch.ACCENTS -> R.string.to_accents; Ch.PUNCT -> R.string.to_punct
        else -> R.string.to_text
    }

    fun firstMissing(ch: Ch) = Tpl.chapters.getValue(ch).firstOrNull { !store.done(it) }

    fun openChapter(ch: Ch) = go(firstMissing(ch)?.let { Scr.Cap(it) } ?: Scr.End(ch))

    fun openText() = go(Scr.TextS((0 until 8).firstOrNull { !store.textDone(it) } ?: 0))

    /** Prochaine case vide du chapitre après celle-ci (puis depuis le début) ; null s'il n'y en a plus. */
    fun nextItem(item: Item): Item? {
        val list = Tpl.chapters.getValue(item.ch); val i = list.indexOf(item)
        return (list.drop(i + 1) + list.take(i)).firstOrNull { !store.done(it) }
    }

    fun continueTarget(): Scr = when {
        store.pen == null -> Scr.PenS
        else -> Tpl.chapters.keys.firstNotNullOfOrNull { firstMissing(it) }?.let { Scr.Cap(it) }
            ?: (0 until 8).firstOrNull { !store.textDone(it) }?.let { Scr.TextS(it) } ?: Scr.Send
    }

    fun continueLabel(t: Scr) = when (t) {
        Scr.PenS -> act.getString(R.string.continue_pen)
        is Scr.Cap -> if (t.item.char[0].isLetter() && t.item.variant == 1) act.getString(R.string.continue_letter, t.item.char)
            else act.getString(R.string.continue_item, t.item.label)
        is Scr.TextS -> act.getString(R.string.continue_text)
        else -> act.getString(R.string.continue_send)
    }

    fun instruction(item: Item) = act.getString(when (Tpl.kind(item)) {
        Tpl.Kind.LOWER -> R.string.cap_lower; Tpl.Kind.UPPER -> R.string.cap_upper; Tpl.Kind.DIGIT -> R.string.cap_digit
        Tpl.Kind.VARIANT -> R.string.cap_variant; Tpl.Kind.MARK -> R.string.cap_mark; Tpl.Kind.CHAR -> R.string.cap_char; Tpl.Kind.SIGN -> R.string.cap_sign
    }, item.char)

    fun hint(item: Item) = act.getString(when (Tpl.kind(item)) {
        Tpl.Kind.VARIANT -> R.string.hint_variant; Tpl.Kind.MARK -> R.string.hint_mark; else -> R.string.hint_plain
    })

    fun flagLabel(f: Measure.Flag) = act.getString(when (f) {
        Measure.Flag.HIGH -> R.string.st_high; Measure.Flag.LOW -> R.string.st_low; Measure.Flag.BIG -> R.string.st_big
        Measure.Flag.SMALL -> R.string.st_small; else -> R.string.st_empty
    })

    fun joinAnd(list: List<String>) = when (list.size) {
        0 -> ""; 1 -> list[0]
        else -> list.dropLast(1).joinToString(", ") + act.getString(R.string.and) + list.last()
    }

    // ---- Nombres, dans la langue de l'appli
    fun num(v: Float, d: Int): String = String.format(locale, "%.${d}f", v)
    fun mm(v: Float) = act.getString(R.string.mm, num(v, 1))
    fun signedMm(v: Float) = act.getString(R.string.mm, (if (v < -0.04f) "−" else if (v > 0.04f) "+" else "") + num(Math.abs(v), 1))
    fun deg(v: Float) = act.getString(R.string.deg, Math.round(v))
    fun pct(v: Float) = act.getString(R.string.pct, Math.round(v * 100))
    fun pctInt(v: Int) = act.getString(R.string.pct, v)

    /** Avance moyenne par caractère dans le texte (mm), apprise sur les phrases déjà écrites. */
    fun textAdvance(except: Int): Float {
        var ext = 0f; var chars = 0
        for (j in 0 until 8) {
            if (j == except) continue
            val e = store.texts[j] ?: continue
            val m = e.model ?: continue
            if (e.strokes.isEmpty()) continue
            ext += e.strokes.maxOf { it.maxX }; chars += m.length
        }
        return if (chars > 20) ext / chars else 2.6f
    }

    /** Paires liées présentes dans ce qui est écrit (la phrase en cours jusqu'à sa progression). */
    fun learnedPairs(current: Int, progress: Float): Set<String> {
        val out = HashSet<String>()
        for (j in 0 until 8) {
            val e = store.texts[j] ?: continue
            val m = e.model ?: continue
            if (e.strokes.isEmpty()) continue
            out += Tpl.bigrams(m, if (j == current) progress.toInt() else m.length)
        }
        return out
    }

    fun setLang(l: String) {
        store.prefs.edit().putString("lang", l).commit()
        act.recreate()
    }

    /** Fabrique la police sur la tablette ; l'aperçu charge le fichier produit (TTF ou OTF) pour vérifier qu'il s'ouvre. */
    fun makeFont(name: String, format: FontFile.Format, share: Boolean, harmonize: Boolean, link: Boolean, done: (Boolean, String, android.graphics.Typeface?) -> Unit) {
        store.saveName(name)
        deliver(format, share, done) {
            val font = FontBuilder.build(store, name, harmonize, link)
            if (font.glyphs.size <= 3) error(act.getString(R.string.font_empty))
            Triple(font, name, if (link && font.joins == null) act.getString(R.string.link_apart) else null)
        }
    }

    /** Lie une police déjà faite par mPLUME ou mFONTS : nouveau fichier et nouveau nom, l'original n'est pas touché. */
    fun linkFont(uri: android.net.Uri, format: FontFile.Format, done: (Boolean, String, android.graphics.Typeface?) -> Unit) = deliver(format, false, done) {
        val bytes = act.contentResolver.openInputStream(uri)?.use { it.readNBytesMax(24 shl 20) } ?: error(act.getString(R.string.link_unread))
        val font = try { FontReader(bytes).read() } catch (e: FontReader.Bad) { error(act.getString(if (e.linked) R.string.link_already else R.string.link_unread)) }
        val joined = Liaison.link(font) ?: error(act.getString(R.string.link_apart))
        val name = act.getString(R.string.link_name, font.family)
        Triple(FontBuilder.Font(name, joined.glyphs, joined.alternates, joined.joins), name, null)
    }

    private fun java.io.InputStream.readNBytesMax(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(1 shl 16)
        while (true) { val n = read(buf); if (n < 0) return out.toByteArray(); out.write(buf, 0, n); if (out.size() > max) error(act.getString(R.string.link_unread)) }
    }

    /** Écrit la police rendue par [make] (police, nom, remarque) dans Documents/mPLUME, ou la partage. */
    private fun deliver(format: FontFile.Format, share: Boolean, done: (Boolean, String, android.graphics.Typeface?) -> Unit, make: () -> Triple<FontBuilder.Font, String, String?>) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            val r = runCatching {
                val (font, name, note) = make()
                val bytes = FontFile.write(font, format)
                val check = if (format == FontFile.Format.WOFF) FontFile.ttf(font) else bytes
                val tmp = java.io.File(act.cacheDir, "apercu." + (if (format == FontFile.Format.OTF) "otf" else "ttf")).apply { writeBytes(check) }
                val tf = android.graphics.Typeface.Builder(tmp).build() ?: error(act.getString(R.string.font_invalid))
                val file = Mplume.fileName(name, format.ext)
                if (share) main.post { runCatching { Mplume.shareBytes(act, file, bytes, format.mime) } } else Mplume.saveBytes(act, file, bytes, format.mime)
                Pair(act.getString(R.string.font_made, file, font.glyphs.count { it.unicode != null }) + (note?.let { " $it" } ?: ""), tf)
            }
            main.post {
                r.fold({ done(true, it.first, it.second) },
                    { done(false, act.getString(R.string.font_failed, it.message ?: it.javaClass.simpleName), null) })
            }
        }.start()
    }

    // ---- Envoi au Mac (Wi-Fi, puis Bluetooth)
    sealed class Phase {
        data object Idle : Phase()
        data class Searching(val via: String) : Phase()
        class Code(val pairing: Link.Pairing, val wrong: Boolean = false) : Phase()
        data class Approve(val mac: String) : Phase()
        data class Sending(val via: String) : Phase()
        data class Done(val file: String) : Phase()
        data class Failed(val msg: String) : Phase()
    }
    var phase by mutableStateOf<Phase>(Phase.Idle)
    var pairedMac by mutableStateOf(Link.paired(act)?.mac)
    private var pendingBle: ((Boolean) -> Unit)? = null

    private fun bleGranted() = Build.VERSION.SDK_INT < 31 || listOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT)
        .all { act.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }

    /** Le Bluetooth ne sert que si le Wi-Fi échoue, mais l'autorisation se demande avant, sur le fil d'affichage. */
    private fun withBle(action: (Boolean) -> Unit) {
        if (bleGranted()) { action(true); return }
        pendingBle = action
        act.askBle()
    }

    fun onBlePermission(granted: Boolean) { val a = pendingBle; pendingBle = null; a?.invoke(granted) }

    private fun failure(e: Throwable) = when (e.message) {
        "wifi", "introuvable" -> act.getString(R.string.mac_notfound)
        "bluetooth-off" -> act.getString(R.string.bt_off)
        "unpaired" -> { pairedMac = null; act.getString(R.string.mac_forgot_me) }
        "refused" -> act.getString(R.string.pair_refused)
        "busy" -> act.getString(R.string.pair_busy)
        else -> if (e is java.io.IOException) act.getString(R.string.link_cut)
                else act.getString(R.string.link_failed, e.message ?: e.javaClass.simpleName)
    }

    private fun background(work: () -> Unit) = Thread {
        runCatching(work).onFailure { e ->
            (phase as? Phase.Code)?.pairing?.pipe?.let { runCatching { it.close() } }
            Handler(Looper.getMainLooper()).post { phase = Phase.Failed(failure(e)) }
        }
    }.start()
    private fun ui(f: () -> Unit) = Handler(Looper.getMainLooper()).post(f)

    /**
     * Ouvre la liaison : Wi-Fi d'abord ; si le Mac n'y est pas, l'autorisation Bluetooth est demandée (une fois)
     * et la recherche continue en Bluetooth. [then] s'exécute hors du fil d'affichage.
     */
    private fun connect(then: (Pipe) -> Unit) {
        phase = Phase.Searching("wifi")
        background {
            val wifi = runCatching { Link.open(act, ble = false) {} }.getOrNull()
            if (wifi != null) { then(wifi); return@background }
            ui {
                withBle { granted ->
                    if (!granted) { phase = Phase.Failed(act.getString(R.string.mac_notfound)); return@withBle }
                    phase = Phase.Searching("bluetooth")
                    background { then(Link.openBle(act)) }
                }
            }
        }
    }

    fun pair() = connect { pipe ->
        val p = runCatching { Link.pairStart(act, pipe) }.onFailure { pipe.close() }.getOrThrow()
        ui { phase = Phase.Code(p) }
    }

    fun confirm(p: Link.Pairing, typed: String) = background {
        if (Link.pairFinish(act, p, typed) { ui { phase = Phase.Approve(p.mac) } }) { p.pipe.close(); ui { pairedMac = Link.paired(act)?.mac; phase = Phase.Idle } }
        else ui { phase = Phase.Code(p, wrong = true) }
    }

    fun cancelPairing() { (phase as? Phase.Code)?.pairing?.pipe?.let { runCatching { it.close() } }; phase = Phase.Idle }

    fun forgetMac() { Link.forget(act); pairedMac = null; phase = Phase.Idle }

    fun sendToMac(name: String) {
        store.saveName(name)
        val model = Build.MODEL.replace('_', ' '); val dpi = act.resources.displayMetrics.densityDpi
        connect { pipe ->
            pipe.use {
                ui { phase = Phase.Sending(pipe.via) }
                val bytes = Mplume.build(store, name, lang, model, dpi, signature = true).toByteArray(Charsets.UTF_8)
                val file = Link.send(act, pipe, name, bytes)
                ui { phase = Phase.Done(file) }
            }
        }
    }

    /** Signature en PNG, PDF (version choisie) ou TTF (toutes les versions écrites). */
    fun saveSign(version: Int, share: Boolean, done: (Boolean, String) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val f = Sign.Format.entries[store.signFormat]
        val who = store.signName.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim()
        val family = if (who.isEmpty()) act.getString(R.string.sign_file) else who
        val suffix = if (f == Sign.Format.TTF || version == 0) "" else " - " + act.getString(if (version == 1) R.string.sign_v2 else R.string.sign_v3).lowercase(locale)
        val traces = (0 until 3).map { store.sign(it) }
        val weight = Sign.WEIGHTS[store.signWeight]; val color = Sign.COLORS[store.signColor]
        Thread {
            val r = runCatching {
                val bytes = when (f) {
                    Sign.Format.PNG -> Sign.png(traces[version]!!, weight, color)
                    Sign.Format.PDF -> Sign.pdf(traces[version]!!, weight, color)
                    Sign.Format.TTF -> FontFile.ttf(Sign.font(traces, weight, family))
                }
                val file = Mplume.fileName(family.take(48) + suffix, f.ext)
                if (share) main.post { runCatching { Mplume.shareBytes(act, file, bytes, f.mime) } } else Mplume.saveBytes(act, file, bytes, f.mime)
                file
            }
            main.post {
                r.fold({ done(true, if (share) "" else act.getString(R.string.sign_saved, it)) },
                    { done(false, act.getString(R.string.save_failed, it.message ?: it.javaClass.simpleName)) })
            }
        }.start()
    }

    fun export(name: String, share: Boolean, done: (Boolean, String) -> Unit) {
        store.saveName(name)
        val main = Handler(Looper.getMainLooper())
        val model = Build.MODEL.replace('_', ' ')
        val dpi = act.resources.displayMetrics.densityDpi
        Thread {
            val r = runCatching {
                val json = Mplume.build(store, name, lang, model, dpi)
                if (share) { main.post { runCatching { Mplume.share(act, name, json) } }; "" } else Mplume.save(act, name, json)
            }
            main.post {
                r.fold({ done(true, if (share) "" else act.getString(R.string.saved, it)) },
                    { done(false, act.getString(R.string.save_failed, it.message ?: it.javaClass.simpleName)) })
            }
        }.start()
    }
}

class MainActivity : ComponentActivity() {
    private var app: App? = null
    private val guard = PalmGuard { app?.screen.let { it is Scr.Cap || it is Scr.TextS || it is Scr.SignS } }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val out = guard.filter(ev)
        if (out.size == 1 && out[0].actionMasked == ev.actionMasked && out[0].pointerCount == ev.pointerCount) {
            out[0].recycle(); return super.dispatchTouchEvent(ev)
        }
        for (m in out) { super.dispatchTouchEvent(m); m.recycle() }
        return true
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        guard.pen(ev)
        return super.dispatchGenericMotionEvent(ev)
    }
    private val blePermission = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        app?.onBlePermission(r.values.all { it })
    }

    private var onFont: ((android.net.Uri) -> Unit)? = null
    private val fontPicker = registerForActivityResult(object : androidx.activity.result.contract.ActivityResultContracts.OpenDocument() {
        // Le sélecteur s'ouvre sur Documents/mPLUME, où l'appli range ses polices.
        override fun createIntent(context: android.content.Context, input: Array<String>) = super.createIntent(context, input).putExtra(
            android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/mPLUME"))
    }) { u ->
        val f = onFont; onFont = null; if (u != null) f?.invoke(u)
    }

    /** Choix d'un fichier de police (les types MIME des polices varient d'un appareil à l'autre : le contenu est vérifié à la lecture). */
    fun pickFont(then: (android.net.Uri) -> Unit) { onFont = then; runCatching { fontPicker.launch(arrayOf("*/*")) } }

    fun askBle() {
        if (Build.VERSION.SDK_INT >= 31) blePermission.launch(arrayOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT))
        else app?.onBlePermission(true)
    }

    override fun attachBaseContext(base: Context) {
        val lang = base.getSharedPreferences("mplume", Context.MODE_PRIVATE).getString("lang", null)
        if (lang == null) { super.attachBaseContext(base); return }
        val cfg = Configuration(base.resources.configuration).apply { setLocale(Locale(lang)) }
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(applicationContext).also { it.load() }
        val app = App(this, store).also { this.app = it }
        setContent {
            val pal = if (store.theme == "dark") DarkPal else SandPal
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !pal.dark; isAppearanceLightNavigationBars = !pal.dark
                }
            }
            CompositionLocalProvider(LocalPal provides pal) {
                Box(Modifier.fillMaxSize().background(pal.surf).systemBarsPadding()) {
                    if (store.loaded) Root(app)
                }
            }
        }
    }
}

@Composable
private fun Root(app: App) {
    val s = app.screen
    BackHandler(s != Scr.Home) {
        app.go(when (s) { is Scr.Review -> s.back; else -> Scr.Home })
    }
    when (s) {
        Scr.Home -> HomeScreen(app)
        Scr.PenS -> PenScreen(app)
        is Scr.Cap -> CaptureScreen(app, s.item)
        is Scr.End -> EndScreen(app, s.ch)
        is Scr.TextS -> TextScreen(app, s.i)
        is Scr.Review -> ReviewScreen(app, s.item, s.back)
        Scr.Send -> SendScreen(app)
        Scr.SignS -> SignScreen(app)
        Scr.Settings -> SettingsScreen(app)
    }
}
