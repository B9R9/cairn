package dev.cairn.agent.domains.modules

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Les photos des fiches, dans un dossier privé de l'app. Elles n'entrent pas dans la galerie et ne partent nulle part. */
internal class CardPhotos(private val context: Context) {
    private val folder = File(context.filesDir, "modules/photos")

    fun newName(): String { folder.mkdirs(); return "${UUID.randomUUID()}.jpg" }
    fun uri(name: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, name))

    /** Copie une photo de la galerie. Renvoie son nom, ou null si elle est illisible. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = newName()
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { from -> File(folder, name).outputStream().use { from.copyTo(it) } }
            name
        }.onFailure { Log.w("Cairn", "Photo non copiée", it); File(folder, name).delete() }.getOrNull()
    }

    /** L'image, réduite à [side] pixels au plus. */
    suspend fun load(name: String, side: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(folder, name))) { decoder, info, _ ->
                decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) / side).coerceAtLeast(1))
            }
        }.getOrNull()
    }

    fun forget(name: String) { File(folder, name).delete() }

    /** Efface les photos qu'aucune fiche n'utilise. Une photo récente peut appartenir à une fiche en cours de saisie. */
    fun purge(used: Set<String>, now: Long = System.currentTimeMillis()) {
        folder.listFiles()?.filter { it.name !in used && now - it.lastModified() > DAY }?.forEach { it.delete() }
    }

    private companion object { const val DAY = 86_400_000L }
}
