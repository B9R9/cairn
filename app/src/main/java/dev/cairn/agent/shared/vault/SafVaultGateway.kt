package dev.cairn.agent.shared.vault

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Vault via Storage Access Framework. DocumentsContract plutôt que DocumentFile : une requête par dossier. */
class SafVaultGateway(
    private val context: Context,
    private val treeUri: () -> Uri?,
) : VaultGateway {
    private data class Doc(val id: String, val name: String, val isFolder: Boolean, val modified: Long)

    private val resolver get() = context.contentResolver

    override suspend fun fileNames(folder: String): Set<String> = onVault { tree ->
        val folderId = ensureFolders(tree).getValue(folder)
        children(tree, folderId).map { it.name }.toSet()
    }

    override suspend fun create(folder: String, name: String, content: String): VaultNote = onVault { tree ->
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, ensureFolders(tree).getValue(folder))
        // octet-stream : le fournisseur garde le nom tel quel (pas de « .md.md »).
        val uri = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
            ?: throw IOException("Création du fichier refusée")
        try {
            val stream = resolver.openOutputStream(uri, "w") ?: throw IOException("Écriture refusée")
            stream.use { it.write(content.toByteArray()) }
        } catch (e: Exception) {
            // Pas de note vide ou tronquée laissée dans le vault.
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw e
        }
        val written = resolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: name
        // lastModified = 0 : la prochaine synchronisation relit la note et prend la date réelle.
        VaultNote(uri.toString(), "$folder/$written", lastModified = 0)
    }

    override suspend fun listNotes(): List<VaultNote> = onVault { tree ->
        val notes = mutableListOf<VaultNote>()
        fun walk(id: String, prefix: String) {
            for (doc in children(tree, id)) {
                if (doc.name.startsWith(".")) continue
                if (doc.isFolder) walk(doc.id, "$prefix${doc.name}/")
                else if (doc.name.endsWith(".md", ignoreCase = true)) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, doc.id)
                    notes += VaultNote(uri.toString(), prefix + doc.name, doc.modified)
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), "")
        notes
    }

    override suspend fun read(uri: String, maxChars: Int): String = onVault {
        val stream = resolver.openInputStream(Uri.parse(uri)) ?: throw IOException("Lecture refusée")
        stream.bufferedReader().use { reader ->
            val buffer = CharArray(8192)
            val text = StringBuilder()
            while (text.length < maxChars) {
                val count = reader.read(buffer, 0, minOf(buffer.size, maxChars - text.length))
                if (count < 0) break
                text.appendRange(buffer, 0, count)
            }
            text.toString()
        }
    }

    override suspend fun write(uri: String, content: String): VaultNote {
        val before = read(uri, Int.MAX_VALUE)
        return onVault { tree ->
            val doc = Uri.parse(uri)
            try {
                overwrite(doc, content)
            } catch (e: Exception) {
                // Pas de note tronquée laissée dans le vault.
                runCatching { overwrite(doc, before) }
                throw e
            }
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val path = DocumentsContract.getDocumentId(doc).removePrefix(rootId).trimStart('/')
            VaultNote(uri, path, lastModified = 0)
        }
    }

    override suspend fun delete(uri: String) = onVault {
        if (!DocumentsContract.deleteDocument(resolver, Uri.parse(uri))) throw IOException("Suppression refusée")
    }

    private fun overwrite(doc: Uri, content: String) {
        val stream = resolver.openOutputStream(doc, "wt") ?: throw IOException("Écriture refusée")
        stream.use { it.write(content.toByteArray()) }
    }

    private suspend fun <T> onVault(block: (Uri) -> T): T = withContext(Dispatchers.IO) {
        val tree = treeUri() ?: throw VaultNotConfigured()
        if (resolver.persistedUriPermissions.none { it.uri == tree && it.isWritePermission }) {
            throw VaultPermissionLost()
        }
        try {
            block(tree)
        } catch (e: SecurityException) {
            throw VaultPermissionLost()
        }
    }

    /** Idempotent. Retourne l'identifiant de chaque dossier de [VAULT_FOLDERS]. */
    private fun ensureFolders(tree: Uri): Map<String, String> {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val existing = children(tree, rootId).filter { it.isFolder }.associate { it.name to it.id }
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        return VAULT_FOLDERS.associateWith { name ->
            existing[name] ?: DocumentsContract.createDocument(resolver, root, Document.MIME_TYPE_DIR, name)
                ?.let(DocumentsContract::getDocumentId)
                ?: throw IOException("Impossible de créer le dossier $name")
        }
    }

    /** Lève plutôt que de renvoyer une liste partielle : l'index ne doit pas purger des notes existantes. */
    private fun children(tree: Uri, parentId: String): List<Doc> {
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED,
        )
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val cursor = resolver.query(uri, columns, null, null, null) ?: throw IOException("Dossier illisible")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    add(Doc(it.getString(0), it.getString(1), it.getString(2) == Document.MIME_TYPE_DIR, it.getLong(3)))
                }
            }
        }
    }
}
