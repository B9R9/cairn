package dev.cairn.agent.shared.llm

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Télécharge et vérifie les modèles GGUF depuis un manifest JSON.
 * - Télécharge vers filesDir/models/<id>.gguf
 * - Vérifie sha256 et taille avant d'autoriser le chargement
 * - Supporte le push ADB (/data/local/tmp/models/) comme source alternative
 */
class ModelDownloader(private val context: Context) {

    private val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    /** Liste les modèles déjà téléchargés et vérifiés. */
    fun installedModels(): List<File> =
        modelsDir.listFiles()?.filter { it.extension == "gguf" }?.sortedBy { it.name } ?: emptyList()

    /** Vérifie qu'un fichier .gguf est intact (taille + sha256). */
    fun verifyModel(file: File, expectedSha256: String, expectedSize: Long): Boolean {
        if (!file.exists() || file.length() != expectedSize) return false
        val actualSha = sha256(file)
        return actualSha.equals(expectedSha256, ignoreCase = true)
    }

    /** Télécharge un modèle depuis son URL et vérifie l'intégrité. */
    suspend fun downloadModel(info: ModelInfo, onProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val target = File(modelsDir, "${info.id}.gguf")
        val checkIntegrity = info.sizeBytes > 0 && info.sha256.isNotBlank() && !info.sha256.startsWith("À_")
        if (target.exists() && (!checkIntegrity || verifyModel(target, info.sha256, info.sizeBytes))) {
            onProgress(1f)
            return@withContext target
        }

        val connection = java.net.URL(info.url).openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 60_000
        connection.connect()

        val totalBytes = connection.contentLengthLong
        val input = connection.inputStream
        val output = target.outputStream()

        var downloaded = 0L
        val buffer = ByteArray(8192)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                downloaded += read
                if (totalBytes > 0) onProgress(downloaded.toFloat() / totalBytes)
            }
        } finally {
            input.close()
            output.close()
            connection.disconnect()
        }

        // Vérification après téléchargement (uniquement si sha256/taille fournis)
        if (checkIntegrity && !verifyModel(target, info.sha256, info.sizeBytes)) {
            target.delete()
            throw SecurityException("Intégrité du modèle ${info.id} échouée (sha256 ou taille)")
        }
        onProgress(1f)
        target
    }

    /** Parse un manifest JSON en liste de ModelInfo. */
    fun parseManifest(json: String): List<ModelInfo> {
        val obj = JSONObject(json)
        val array = obj.getJSONArray("models")
        return (0 until array.length()).map { i ->
            val m = array.getJSONObject(i)
            ModelInfo(
                id = m.getString("id"),
                name = m.getString("name"),
                url = m.getString("url"),
                sha256 = m.getString("sha256"),
                sizeBytes = m.getLong("sizeBytes"),
                ramEstimateBytes = m.optLong("ramEstimateBytes", 1_200L * 1024 * 1024),
                level = m.optInt("level", 1),
                nCtx = m.optInt("nCtx", 1024),
                threads = m.optInt("threads", 4),
            )
        }
    }

    /** Calcule le sha256 d'un fichier. */
    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** Chemin de push ADB (lecture directe, pas de téléchargement). */
        const val ADB_MODELS_DIR = "/data/local/tmp/models"
    }
}
