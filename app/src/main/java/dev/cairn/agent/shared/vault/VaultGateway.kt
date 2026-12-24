package dev.cairn.agent.shared.vault

/** Dossiers créés par Cairn à la racine du vault. */
val VAULT_FOLDERS = listOf(
    "00 - Inbox", "01 - Journal", "02 - Sport & Gravel",
    "03 - Finances & Reçus", "04 - Références", "05 - Cuisine & Courses",
)
val INBOX = VAULT_FOLDERS.first()

/** [path] est relatif à la racine du vault, ex. « 00 - Inbox/note.md ». */
data class VaultNote(val uri: String, val path: String, val lastModified: Long)

class VaultNotConfigured : Exception("Aucun vault choisi")
class VaultPermissionLost : Exception("L'accès au vault a été perdu")

/** Accès au vault. Toutes les fonctions lèvent [VaultNotConfigured] ou [VaultPermissionLost]. */
interface VaultGateway {
    /** Noms des fichiers de [folder]. Crée au passage les dossiers manquants de [VAULT_FOLDERS]. */
    suspend fun fileNames(folder: String): Set<String>

    /** Crée un fichier neuf, sans jamais écraser. Le nom retenu par Android est dans le `path` renvoyé. */
    suspend fun create(folder: String, name: String, content: String): VaultNote

    /** Toutes les notes `.md` du vault, hors dossiers cachés. */
    suspend fun listNotes(): List<VaultNote>

    suspend fun read(uri: String, maxChars: Int): String

    /** Remplace le contenu d'une note existante. */
    suspend fun write(uri: String, content: String): VaultNote

    suspend fun delete(uri: String)
}
