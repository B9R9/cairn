package dev.cairn.agent.domains.items

import android.net.Uri
import androidx.room.withTransaction
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.CaptureResult
import dev.cairn.agent.domains.capture.CaptureSource
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.domains.capture.stripFrontmatter
import dev.cairn.agent.domains.sharing.Response
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.VaultFtsEntity
import dev.cairn.agent.shared.vault.VaultGateway
import dev.cairn.agent.shared.vault.VaultNotConfigured
import dev.cairn.agent.shared.vault.VaultPermissionLost
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Seul point d'écriture des notes et actions. Les notes suivent leur fichier Obsidian dans les deux sens ;
 * sans vault, elles restent dans Cairn et sont écrites dès qu'il est accessible.
 * Les fonctions qui touchent au vault renvoient un message d'erreur, ou null si tout va bien.
 */
class ItemRepository(
    private val database: CairnDatabase,
    private val vault: VaultGateway,
    private val index: IndexVaultNotes,
    private val capture: CaptureQuickNote,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.itemDao()

    /** Une synchronisation ne doit pas croiser une écriture : elle verrait un fichier sans son item. */
    private val mutex = Mutex()

    fun observeAll() = dao.observeAll()

    suspend fun create(item: NewItem): Long = createAll(listOf(item)).single()

    /** Crée tous les items ou aucun. Les notes sont ensuite écrites dans le vault. */
    suspend fun createAll(items: List<NewItem>): List<Long> = mutex.withLock {
        dao.insertAll(items.map(::entity)).also { ids -> ids.forEach { export(it) } }
    }

    /** Crée une note et les items qui en découlent, en une transaction. Renvoie l'identifiant de la note. */
    suspend fun createWithChildren(parent: NewItem, children: List<NewItem>): Long = mutex.withLock {
        val ids = database.withTransaction {
            val id = dao.insert(entity(parent))
            listOf(id) + dao.insertAll(children.map { entity(it.copy(parentId = id)) })
        }
        ids.forEach { export(it) }
        ids.first()
    }

    /** Cocher une action répétée crée la suivante, dont l'échéance est renvoyée. Décocher la retire. */
    suspend fun setDone(id: Long, done: Boolean): Long? = mutex.withLock {
        database.withTransaction {
            val item = dao.byId(id)?.takeIf { it.done != done } ?: return@withTransaction null
            val time = now()
            if (!done) {
                val next = item.nextId?.let { dao.byId(it) }
                if (next != null && !next.done) dao.delete(next.id)
                // Une suite déjà faite porte la répétition : la garder ici la doublerait.
                val repeat = item.repeat.takeIf { next?.done != true }
                dao.update(item.copy(done = false, nextId = null, repeat = repeat, updatedAt = time))
                return@withTransaction null
            }
            val next = nextDue(item, time)?.let { due ->
                val copy = item.copy(id = 0, dueAt = due, createdAt = time, updatedAt = time)
                val nextId = dao.insert(copy)
                // Chacun doit répondre à nouveau pour la nouvelle date.
                val sharing = database.sharingDao()
                sharing.insertLinks(sharing.links(id).map { it.copy(itemId = nextId, response = Response.PENDING) })
                nextId to due
            }
            dao.update(item.copy(done = true, nextId = next?.first, updatedAt = time))
            next?.second
        }
    }

    private fun nextDue(item: ItemEntity, now: Long): Long? {
        val repeat = Repeat.parse(item.repeat) ?: return null
        val zone = ZoneId.systemDefault()
        val last = Instant.ofEpochMilli(item.dueAt ?: return null).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return repeat.next(last.toLocalDate(), today)?.atTime(last.toLocalTime())?.atZone(zone)?.toInstant()?.toEpochMilli()
    }

    suspend fun update(item: ItemEntity): String? = mutex.withLock {
        val before = dao.byId(item.id) ?: return "Cet item n'existe plus."
        // Le lien vers le fichier peut avoir changé depuis l'ouverture du formulaire.
        val after = item.copy(docUri = before.docUri, updatedAt = now())
        val oldText = joinNoteText(before.title, before.details)
        val newText = joinNoteText(after.title, after.details)
        if (before.docUri != null && oldText != newText) {
            guarded { rewrite(before.docUri, oldText, newText) }?.let { return it }
        }
        dao.update(after)
        if (after.docUri == null) export(after.id)
        null
    }

    /** Supprime aussi le fichier Obsidian d'une note. */
    suspend fun delete(id: Long): String? = mutex.withLock {
        val item = dao.byId(id) ?: return null
        if (item.docUri != null) {
            guarded {
                vault.delete(item.docUri)
                database.vaultFtsDao().deleteByUri(item.docUri)
            }?.let { return it }
        }
        dao.delete(id)
        null
    }

    /** Reprend les notes `cairn` du vault, puis y écrit celles qui n'y sont pas encore. */
    suspend fun sync(): String? = mutex.withLock {
        val problem = guarded {
            index.sync()
            importNotes()
        }
        if (problem == null) dao.notes().filter { it.docUri == null }.forEach { export(it.id) }
        problem
    }

    private suspend fun importNotes() = database.withTransaction {
        val fts = database.vaultFtsDao()
        val files = fts.trackedNotes()
        val present = fts.indexed().map { it.docUri }.toSet()
        val items = dao.notes()
        val linked = items.filter { it.docUri in present }.associateBy { it.docUri }
        val vanished = items.filter { it.docUri != null && it.docUri !in present }.toMutableList()
        val local = items.filter { it.docUri == null }.toMutableList()

        for (file in files) {
            val known = linked[file.docUri]
                // Fichier déplacé dans Obsidian : même nom, autre dossier. L'item garde son importance et sa date.
                ?: vanished.find { fileName(it.docUri!!) == "${file.title}.md" }?.also { vanished.remove(it) }
                // Fichier écrit juste avant une interruption : il n'est pas encore lié à son item.
                ?: local.find { sameNoteText(joinNoteText(it.title, it.details), file.body) }?.also { local.remove(it) }
            val (title, details) = splitNoteText(file.body)
            when {
                known == null -> dao.insert(imported(file, title, details))
                !sameNoteText(joinNoteText(known.title, known.details), file.body) ->
                    dao.update(known.copy(title = title, details = details, docUri = file.docUri, updatedAt = now()))
                known.docUri != file.docUri -> dao.setDocUri(known.id, file.docUri)
            }
        }
        vanished.forEach { dao.delete(it.id) }
    }

    private fun imported(file: VaultFtsEntity, title: String, details: String): ItemEntity {
        val time = createdAt(file)
        return ItemEntity(
            kind = ItemKind.NOTE, title = title, details = details, docUri = file.docUri,
            createdAt = time, updatedAt = time,
        )
    }

    /** L'heure de capture est dans le nom du fichier ; sinon, la date de modification. */
    private fun createdAt(file: VaultFtsEntity): Long =
        runCatching {
            LocalDateTime.parse(file.title.take(STAMP_LENGTH), STAMP)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull() ?: file.updatedAt.takeIf { it > 0 } ?: now()

    /** Sans effet pour une action ou une note déjà écrite. Un échec est repris à la prochaine synchronisation. */
    private suspend fun export(id: Long) {
        val item = dao.byId(id)?.takeIf { it.kind == ItemKind.NOTE && it.docUri == null } ?: return
        val source = when (item.source) {
            ItemSource.MANUAL -> CaptureSource.TEXT
            ItemSource.VOICE -> CaptureSource.VOICE
            ItemSource.CLIPBOARD -> CaptureSource.CLIPBOARD
            ItemSource.BRAINSTORM -> CaptureSource.BRAINSTORM
        }
        val result = capture.capture(joinNoteText(item.title, item.details), source)
        if (result is CaptureResult.Saved) dao.setDocUri(id, result.uri)
    }

    /** Remplace le texte en gardant le frontmatter, sauf si la note a changé dans Obsidian entre-temps. */
    private suspend fun rewrite(uri: String, oldText: String, newText: String) {
        val content = vault.read(uri, Int.MAX_VALUE)
        val body = stripFrontmatter(content)
        if (!sameNoteText(body, oldText)) throw NoteChanged()
        val header = content.dropLast(body.length)
        val updated = header + newText + "\n"
        val note = vault.write(uri, updated)
        index.index(note, updated)
    }

    private fun entity(item: NewItem): ItemEntity {
        val time = now()
        return ItemEntity(
            kind = item.kind, title = item.title.trim(), details = item.details.trim(),
            importance = item.importance, dueAt = item.dueAt, dueHasTime = item.dueHasTime,
            parentId = item.parentId, source = item.source, createdAt = time, updatedAt = time,
            shared = item.shared, authorId = item.authorId, repeat = item.repeat,
        )
    }

    private suspend fun guarded(block: suspend () -> Unit): String? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: NoteChanged) {
        "Cette note a changé dans Obsidian. Ferme-la, puis rouvre-la avant de la modifier."
    } catch (e: VaultNotConfigured) {
        "Aucun vault choisi : tes notes restent dans Cairn."
    } catch (e: VaultPermissionLost) {
        "Accès au vault perdu : choisis-le à nouveau dans Réglages → Diagnostic système."
    } catch (e: Exception) {
        "Vault inaccessible : ${e.message ?: e.javaClass.simpleName}"
    }
}

private class NoteChanged : Exception()

private fun fileName(docUri: String) = Uri.decode(docUri).substringAfterLast('/')

private const val STAMP_LENGTH = "yyyy-MM-dd_HHmmss".length
private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")
