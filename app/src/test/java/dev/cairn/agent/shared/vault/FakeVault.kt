package dev.cairn.agent.shared.vault

import java.io.IOException
import kotlinx.coroutines.yield

/** Vault en mémoire : path -> (date de modification, contenu). */
class FakeVault : VaultGateway {
    val files = mutableMapOf<String, Pair<Long, String>>()
    var failure: Exception? = null
    var reads = 0

    private fun check() { failure?.let { throw it } }

    override suspend fun fileNames(folder: String): Set<String> {
        check()
        val names = files.keys.filter { it.startsWith("$folder/") }.map { it.substringAfterLast('/') }.toSet()
        yield() // Laisse une autre capture s'intercaler : sans verrou, le test d'anti-collision échoue.
        return names
    }

    override suspend fun create(folder: String, name: String, content: String): VaultNote {
        check()
        val path = "$folder/$name"
        require(path !in files) { "écrasement de $path" }
        files[path] = 1L to content
        return VaultNote(path, path, 0)
    }

    override suspend fun listNotes(): List<VaultNote> {
        check()
        return files.map { (path, file) -> VaultNote(path, path, file.first) }
    }

    override suspend fun read(uri: String, maxChars: Int): String {
        reads++
        return files.getValue(uri).second.take(maxChars)
    }

    override suspend fun write(uri: String, content: String): VaultNote {
        check()
        val (modified, _) = files.getValue(uri)
        files[uri] = modified + 1 to content
        return VaultNote(uri, uri, 0)
    }

    override suspend fun delete(uri: String) {
        check()
        files.remove(uri) ?: throw IOException("absent")
    }
}
