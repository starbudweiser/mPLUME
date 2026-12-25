package fr.stephan.mplume

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/**
 * Fichier .mplume : un seul JSON UTF-8, contrat avec mFONTS (format 1).
 * Coordonnées en mm du gabarit, y vers le bas, origine x au bord gauche de la zone d'écriture, y = 0 sur la ligne de base.
 */
object Mplume {
    fun build(store: Store, name: String, lang: String, model: String, dpi: Int, signature: Boolean = false): String {
        val all = Tpl.all.flatMap { store.traces(it).filterNotNull().filter { t -> !t.empty }.flatMap { t -> t.strokes } }
        val pen = store.pen ?: run {
            val pm = Measure.pressure(all) ?: .5f
            val xs = Tpl.chapters.getValue(Ch.LOWER).filter { it.char in "acemnorsuvwxz" }
                .flatMap { store.traces(it).filterNotNull().filter { t -> !t.empty }.map { t -> -t.minY } }.sorted()
            Pen(Measure.inkWidth(Measure.NIB, pm), pm, xs.getOrNull(xs.size / 2) ?: 6f, 0f)
        }
        val b = StringBuilder(1 shl 20)
        b.append("{\"format\":\"mplume\",\"version\":1,\"template\":1,\"lang\":").append(Json.str(lang))
        b.append(",\"name\":").append(Json.str(name))
        b.append(",\"device\":{\"model\":").append(Json.str(model)).append(",\"dpi\":").append(dpi).append('}')
        b.append(",\"pen\":{\"widthMM\":").append(Json.num(pen.widthMM, 2)).append(",\"pressureMean\":").append(Json.num(pen.pressureMean, 2))
            .append(",\"xHeightMM\":").append(Json.num(pen.xHeightMM, 1)).append('}')
        b.append(",\"glyphs\":[")
        var first = true
        Tpl.all.forEach { item ->
            val traces = store.traces(item).filterNotNull().filter { !it.empty }
            if (traces.isEmpty()) return@forEach
            if (!first) b.append(','); first = false
            b.append("{\"char\":").append(Json.str(item.char)).append(",\"traces\":[")
            traces.forEachIndexed { i, t ->
                if (i > 0) b.append(',')
                b.append("{\"strokes\":["); Store.appendStrokes(b, t.strokes, true); b.append("]}")
            }
            b.append("]}")
        }
        b.append("],\"text\":[")
        first = true
        for (i in 0 until 8) {
            val e = store.texts[i] ?: continue
            if (e.strokes.isEmpty()) continue
            if (!first) b.append(','); first = false
            b.append("{\"model\":").append(e.model?.let { Json.str(it) } ?: "null").append(",\"strokes\":[")
            Store.appendStrokes(b, e.strokes, true); b.append("]}")
        }
        b.append(']')
        // Seulement vers le Mac, par la liaison chiffrée : une signature n'a pas à voyager dans un fichier partagé.
        if (signature && store.signed) {
            b.append(",\"signature\":{\"weight\":").append(Json.num(Sign.WEIGHTS[store.signWeight], 2))
                .append(",\"color\":").append(Json.str("#%06X".format(Sign.COLORS[store.signColor] and 0xFFFFFF))).append(",\"versions\":[")
            for (i in 0 until 3) {
                if (i > 0) b.append(',')
                val t = store.sign(i)
                if (t == null) b.append("null") else { b.append("{\"strokes\":["); Store.appendStrokes(b, t.strokes, true); b.append("]}") }
            }
            b.append("]}")
        }
        b.append(",\"metrics\":{\"baselineMM\":0,\"xHeightMM\":6,\"capHeightMM\":9,\"descenderMM\":4}}")
        return b.toString()
    }

    fun fileName(name: String, ext: String = "mplume") = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().replace(Regex("\\s+"), " ").take(60).ifBlank { "mplume" } + "." + ext

    /** Enregistre dans Documents/mPLUME (remplace le fichier du même nom écrit par l'appli). Rend le nom du fichier. */
    fun save(ctx: Context, name: String, json: String) = saveBytes(ctx, fileName(name), json.toByteArray(Charsets.UTF_8), "application/octet-stream")

    fun saveBytes(ctx: Context, file: String, bytes: ByteArray, mime: String): String {
        val resolver = ctx.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val path = "Documents/mPLUME/"
        val existing = resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(path, file), null)?.use { c ->
            if (c.moveToFirst()) android.content.ContentUris.withAppendedId(collection, c.getLong(0)) else null
        }
        val uri = existing ?: resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: error("MediaStore")
        resolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
        if (existing == null) resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return file
    }

    /** Partage Android : copie dans le cache, puis feuille de partage. */
    fun share(ctx: Context, name: String, json: String) = shareBytes(ctx, fileName(name), json.toByteArray(Charsets.UTF_8), "application/octet-stream")

    fun shareBytes(ctx: Context, file: String, bytes: ByteArray, mime: String) {
        val dir = File(ctx.cacheDir, "partage").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, file); f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(ctx, "fr.stephan.mplume.fichiers", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_SUBJECT, f.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
