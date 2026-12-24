package dev.cairn.agent.shared.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/** Index plein texte des notes du vault. FTS4 car Room ne gère pas FTS5 ; unicode61 ignore casse et accents. */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61, notIndexed = ["doc_uri", "updated_at"])
@Entity(tableName = "vault_fts")
data class VaultFtsEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "rowid") val rowId: Int = 0,
    @ColumnInfo(name = "doc_uri") val docUri: String,
    val title: String,
    val folder: String,
    val body: String,
    val tags: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

data class IndexedNote(
    @ColumnInfo(name = "doc_uri") val docUri: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Dao
interface VaultFtsDao {
    /** Recherche par mots ou préfixes : tous les mots de [text] doivent être présents. */
    suspend fun search(text: String): List<VaultFtsEntity> {
        // Seuls les mots passent, en minuscules : guillemets, « - », OR, NEAR… casseraient la requête MATCH.
        val query = WORD.findAll(text.lowercase()).joinToString(" ") { "${it.value}*" }
        return if (query.isEmpty()) emptyList() else matchRaw(query)
    }

    @Query("SELECT rowid, * FROM vault_fts WHERE vault_fts MATCH :ftsQuery ORDER BY updated_at DESC LIMIT 50")
    suspend fun matchRaw(ftsQuery: String): List<VaultFtsEntity>

    /** Notes créées par Cairn (tag `cairn`), les plus récentes d'abord, sans limite. */
    @Query("SELECT rowid, * FROM vault_fts WHERE tags LIKE '%cairn%' ORDER BY updated_at DESC")
    suspend fun cairnNotes(): List<VaultFtsEntity>

    /** Notes de Cairn, plus celles liées à un item dont le tag a été retiré dans Obsidian. */
    @Query(
        "SELECT rowid, * FROM vault_fts WHERE tags LIKE '%cairn%' " +
            "OR doc_uri IN (SELECT doc_uri FROM items WHERE doc_uri IS NOT NULL)"
    )
    suspend fun trackedNotes(): List<VaultFtsEntity>

    @Query("SELECT doc_uri, updated_at FROM vault_fts")
    suspend fun indexed(): List<IndexedNote>

    @Transaction
    suspend fun upsert(note: VaultFtsEntity) {
        deleteByUri(note.docUri)
        insert(note)
    }

    @Insert
    suspend fun insert(note: VaultFtsEntity)

    @Query("DELETE FROM vault_fts WHERE doc_uri = :docUri")
    suspend fun deleteByUri(docUri: String)
}

private val WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")
