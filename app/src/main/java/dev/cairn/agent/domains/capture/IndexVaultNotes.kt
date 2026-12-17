package dev.cairn.agent.domains.capture

import dev.cairn.agent.shared.db.VaultFtsDao
import dev.cairn.agent.shared.db.VaultFtsEntity
import dev.cairn.agent.shared.vault.VaultGateway
import dev.cairn.agent.shared.vault.VaultNote
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Au-delà, la fin d'une note n'est pas cherchable (une ligne SQLite trop grosse casse la lecture). */
internal const val MAX_INDEXED_CHARS = 200_000

/** Tient `vault_fts` à jour avec les notes du vault. */
class IndexVaultNotes(private val vault: VaultGateway, private val dao: VaultFtsDao) {
    private val mutex = Mutex()

    /** Relit les notes ajoutées ou modifiées, retire les supprimées. */
    suspend fun sync() = mutex.withLock {
        val notes = vault.listNotes()
        val known = dao.indexed().associate { it.docUri to it.updatedAt }
        (known.keys - notes.map { it.uri }.toSet()).forEach { dao.deleteByUri(it) }
        for (note in notes) {
            if (known[note.uri] == note.lastModified) continue
            val content = try {
                vault.read(note.uri, MAX_INDEXED_CHARS)
            } catch (e: IOException) {
                continue // Note illisible pour l'instant : réessayée à la prochaine synchronisation.
            }
            dao.upsert(entry(note, content))
        }
    }

    /** Indexe une note qui vient d'être écrite, sans parcourir le vault. */
    suspend fun index(note: VaultNote, content: String) = mutex.withLock {
        dao.upsert(entry(note, content.take(MAX_INDEXED_CHARS)))
    }

    private fun entry(note: VaultNote, content: String): VaultFtsEntity {
        val frontmatter = FRONTMATTER.find(content)
        val tags = frontmatter?.let { TAGS.find(it.groupValues[1])?.groupValues?.get(1) }.orEmpty()
        return VaultFtsEntity(
            docUri = note.uri,
            title = note.path.substringAfterLast('/').dropLast(".md".length),
            folder = note.path.substringBeforeLast('/', ""),
            body = content.substring(frontmatter?.value?.length ?: 0).trim(),
            tags = tags,
            updatedAt = note.lastModified,
        )
    }
}

private val FRONTMATTER = Regex("\\A---\\r?\\n(.*?)\\r?\\n---[ \\t]*(\\r?\\n|\\z)", RegexOption.DOT_MATCHES_ALL)

/** `tags: [a, b]` ou `tags:` suivi de lignes « - a ». */
private val TAGS = Regex("^tags:[ \\t]*(.*(?:\\r?\\n[ \\t]*- .*)*)", RegexOption.MULTILINE)
