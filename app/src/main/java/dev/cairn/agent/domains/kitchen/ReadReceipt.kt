package dev.cairn.agent.domains.kitchen

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Lecture d'un ticket par le téléphone : le modèle est dans l'app, la photo ne part nulle part. */
class ReadReceipt(private val context: Context) {
    private val photo get() = File(context.cacheDir, "receipts/ticket.jpg")

    /** Où l'appareil photo doit écrire. */
    fun newPhoto(): Uri {
        photo.parentFile?.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", photo)
    }

    /** La photo prise pour l'occasion n'est pas gardée. */
    fun forgetPhoto() { photo.delete() }

    /** Lignes du ticket, ou null si la photo est illisible. */
    suspend fun rows(uri: Uri): List<String>? {
        val image = withContext(Dispatchers.IO) {
            runCatching { InputImage.fromFilePath(context, uri) }.onFailure { Log.w("Cairn", "Photo illisible", it) }.getOrNull()
        } ?: return null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine<Text?> { waiting ->
                recognizer.process(image).addOnCompleteListener { task ->
                    task.exception?.let { Log.w("Cairn", "Ticket non lu", it) }
                    waiting.resume(if (task.isSuccessful) task.result else null)
                }
            }?.let { receiptRows(straighten(it)) }
        } finally {
            recognizer.close()
        }
    }

    /** Une photo un peu penchée mélangerait les prix de deux lignes voisines. */
    private fun straighten(text: Text): List<TextBox> {
        val lines = text.textBlocks.flatMap { it.lines }
        val tilt = lines.map { it.angle }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        val angle = Math.toRadians(-tilt.toDouble())
        return lines.mapNotNull { line ->
            val corners = line.cornerPoints?.takeIf { it.size == 4 } ?: return@mapNotNull null
            val turned = corners.map { (it.x * cos(angle) - it.y * sin(angle)) to (it.x * sin(angle) + it.y * cos(angle)) }
            val top = turned.minOf { it.second }
            val bottom = turned.maxOf { it.second }
            TextBox(line.text, turned.minOf { it.first }.toFloat(), ((top + bottom) / 2).toFloat(), (bottom - top).toFloat())
        }
    }
}
