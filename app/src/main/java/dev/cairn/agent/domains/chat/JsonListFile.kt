package dev.cairn.agent.domains.chat

import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject

/** Une liste dans un fichier JSON, écrite d'un coup pour ne jamais rester à moitié enregistrée. */
internal class JsonListFile<T>(file: File, private val write: (T) -> JSONObject, private val read: (JSONObject) -> T) {
    private val file = AtomicFile(file)

    fun load(): List<T> {
        if (!file.baseFile.exists()) return emptyList()
        return try {
            val array = JSONArray(String(file.readFully()))
            // Une entrée d'une ancienne version ne doit pas faire perdre les autres.
            (0 until array.length()).mapNotNull { runCatching { read(array.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            Log.w("Cairn", "${file.baseFile.name} illisible", e)
            emptyList()
        }
    }

    /** Faux si l'écriture a échoué. */
    fun save(entries: List<T>): Boolean {
        if (entries.isEmpty()) {
            file.delete()
            return true
        }
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w("Cairn", "${file.baseFile.name} non enregistré", e)
            return false
        }
        return try {
            out.write(JSONArray(entries.map(write)).toString().toByteArray())
            file.finishWrite(out)
            true
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w("Cairn", "${file.baseFile.name} non enregistré", e)
            false
        }
    }
}
