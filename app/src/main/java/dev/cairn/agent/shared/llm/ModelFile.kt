package dev.cairn.agent.shared.llm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Le fichier du modèle, 2,6 Go. Cairn n'a accès à Internet que pour la météo : il vient du navigateur, ou du Mac par câble. */
internal class ModelFile(private val context: Context) {
    /** Dossier de l'app accessible par « adb push », effacé avec elle. */
    val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "gemma-4-E2B-it.litertlm")
    private val partial = File(file.path + ".part")

    /** Copie le fichier choisi. [progress] va de 0 à 1, ou reste à null si la taille est inconnue. */
    suspend fun import(source: Uri, progress: (Float?) -> Unit) = withContext(Dispatchers.IO) {
        val size = context.contentResolver.query(source, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
        try {
            partial.delete()
            if (size != null && size > partial.absoluteFile.parentFile!!.usableSpace) throw IOException("il manque de la place sur le téléphone")
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("fichier illisible")
            input.use { from ->
                partial.outputStream().use { to ->
                    val buffer = ByteArray(1 shl 20)
                    var copied = 0L
                    while (true) {
                        ensureActive()
                        val read = from.read(buffer)
                        if (read < 0) break
                        to.write(buffer, 0, read)
                        copied += read
                        progress(size?.takeIf { it > 0 }?.let { copied.toFloat() / it })
                    }
                    if (size != null && copied != size) throw IOException("copie incomplète")
                }
            }
            if (!partial.renameTo(file)) throw IOException("copie impossible")
        } finally {
            partial.delete()
        }
    }

    fun delete() {
        file.delete()
        partial.delete()
        File(context.cacheDir, "llm").deleteRecursively()
    }

    companion object {
        const val DOWNLOAD_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm?download=true"
    }
}
