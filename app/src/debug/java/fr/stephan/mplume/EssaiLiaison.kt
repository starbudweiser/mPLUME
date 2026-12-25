package fr.stephan.mplume

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Essai du moteur sur l'appareil, sans l'appli ni ses données (version debug seulement) :
 * CLASSPATH=apk app_process / fr.stephan.mplume.EssaiLiaison <entrée.mplume|.ttf|.otf> <préfixe de sortie> [force]
 */
object EssaiLiaison {
    @JvmStatic fun main(a: Array<String>) {
        val file = File(a[0]); val out = a[1]; val force = a.getOrNull(2) == "force"; val t0 = System.nanoTime()
        fun ms() = (System.nanoTime() - t0) / 1_000_000
        if (file.extension == "mplume") {
            val o = JSONObject(file.readText())
            fun strokes(j: JSONArray) = (0 until j.length()).map { s -> val p = j.getJSONArray(s); Stroke(FloatArray(p.length() * 5) { p.getJSONArray(it / 5).getDouble(it % 5).toFloat() }) }.filter { it.n > 0 }
            val raw = LinkedHashMap<String, List<Trace>>(); val g = o.getJSONArray("glyphs")
            for (i in 0 until g.length()) {
                val e = g.getJSONObject(i); val c = e.getString("char"); val t = e.getJSONArray("traces")
                raw[c] = (raw[c].orEmpty() + (0 until t.length()).map { Trace(strokes(t.getJSONObject(it).getJSONArray("strokes"))) }.filter { !it.empty }).take(3)
            }
            println("lu en ${ms()} ms")
            for ((n, link) in listOf("libre" to false, "liee" to true)) {
                val f = FontBuilder.build(o.optString("name", "Essai"), raw, emptyList(), true, link)
                println("$n : ${f.glyphs.size} glyphes, liée ${f.joins != null}, ${ms()} ms")
                File("$out-$n.ttf").writeBytes(FontFile.ttf(f)); File("$out-$n.otf").writeBytes(FontFile.otf(f))
            }
        } else {
            val f = try { FontReader(file.readBytes()).read() } catch (e: FontReader.Bad) { println("refusée, déjà liée : ${e.linked}"); return }
            val s = Liaison.style(f)
            println("« ${f.family} » ${f.glyphs.size} glyphes, variantes ${f.alternates.size}, sorties ${s?.exits}, attaques ${s?.entries}, cursive ${s?.cursive}")
            val l = Liaison.link(f, force) ?: run { println("police laissée telle quelle"); return }
            println("liée : ${l.glyphs.size} glyphes, capitales ${l.joins!!.caps.size}, ${ms()} ms")
            File("$out.ttf").writeBytes(FontFile.ttf(l)); File("$out.otf").writeBytes(FontFile.otf(l))
        }
    }
}
