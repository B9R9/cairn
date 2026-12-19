package dev.cairn.agent.shared.llm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ModelDownloaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val downloader = ModelDownloader(context)

    @Test fun `parse manifest JSON valide`() {
        val json = """{
            "models": [
                {
                    "id": "qwen-1.7b",
                    "name": "Qwen 1.7B Q4",
                    "url": "https://example.com/qwen.gguf",
                    "sha256": "abc123",
                    "sizeBytes": 1024000,
                    "ramEstimateBytes": 1258291200
                }
            ]
        }"""

        val models = downloader.parseManifest(json)
        assertEquals(1, models.size)
        assertEquals("qwen-1.7b", models.first().id)
        assertEquals("Qwen 1.7B Q4", models.first().name)
        assertEquals(1024000L, models.first().sizeBytes)
    }

    @Test fun `verifyModel retourne true pour fichier intact`() {
        val file = File(context.filesDir, "test_model.gguf")
        val content = "fake gguf content".toByteArray()
        file.writeBytes(content)

        val sha = sha256(content)
        assertTrue(downloader.verifyModel(file, sha, content.size.toLong()))

        file.delete()
    }

    @Test fun `verifyModel retourne false pour taille incorrecte`() {
        val file = File(context.filesDir, "test_model.gguf")
        file.writeBytes("fake".toByteArray())

        assertFalse(downloader.verifyModel(file, "abc", 9999L))

        file.delete()
    }

    @Test fun `verifyModel retourne false pour sha incorrect`() {
        val file = File(context.filesDir, "test_model.gguf")
        file.writeBytes("fake".toByteArray())

        assertFalse(downloader.verifyModel(file, "wrong_sha", 4L))

        file.delete()
    }

    @Test fun `installedModels liste les gguf presents`() {
        val modelsDir = File(context.filesDir, "models")
        modelsDir.mkdirs()
        File(modelsDir, "a.gguf").writeText("a")
        File(modelsDir, "b.gguf").writeText("b")
        File(modelsDir, "c.txt").writeText("c") // Pas un gguf

        val installed = downloader.installedModels()
        assertEquals(2, installed.size)
        assertTrue(installed.all { it.extension == "gguf" })

        // Cleanup
        modelsDir.deleteRecursively()
    }

    private fun sha256(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(data).joinToString("") { "%02x".format(it) }
    }
}
