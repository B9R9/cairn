package dev.cairn.agent.domains.items

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class ItemKind { NOTE, ACTION }

/** Du moins au plus important : l'ordre de déclaration sert au tri. */
enum class Importance { LOW, NORMAL, HIGH }

enum class ItemSource { MANUAL, VOICE, CLIPBOARD, BRAINSTORM }

/**
 * Note ou action. [title] est la description courte montrée dans les listes, [details] le reste.
 * Une note est aussi un fichier du vault ([docUri]) dès que celui-ci est accessible ; une action reste locale.
 */
@Entity(tableName = "items", indices = [Index("parent_id"), Index("due_at")])
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ItemKind,
    val title: String,
    val details: String = "",
    val importance: Importance = Importance.NORMAL,
    @ColumnInfo(name = "due_at") val dueAt: Long? = null,
    /** Faux : seule la date de [dueAt] compte. */
    @ColumnInfo(name = "due_has_time") val dueHasTime: Boolean = false,
    val done: Boolean = false,
    /** Note dont cette action découle. */
    @ColumnInfo(name = "parent_id") val parentId: Long? = null,
    val source: ItemSource = ItemSource.MANUAL,
    @ColumnInfo(name = "doc_uri") val docUri: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Faux : privé, personne d'autre ne le voit. */
    @ColumnInfo(defaultValue = "0") val shared: Boolean = false,
    /** Personne qui a envoyé l'item, ou null s'il vient de ce téléphone. */
    @ColumnInfo(name = "author_id") val authorId: Long? = null,
    /** Règle de [Repeat] : l'action cochée laisse place à la suivante. */
    @ColumnInfo(name = "repeat_rule") val repeat: String? = null,
    /** Action créée quand celle-ci a été cochée. */
    @ColumnInfo(name = "next_id") val nextId: Long? = null,
)

/** Item à créer : voir [ItemRepository.create]. */
data class NewItem(
    val kind: ItemKind,
    val title: String,
    val details: String = "",
    val importance: Importance = Importance.NORMAL,
    val dueAt: Long? = null,
    val dueHasTime: Boolean = false,
    val parentId: Long? = null,
    val source: ItemSource = ItemSource.MANUAL,
    val shared: Boolean = false,
    val authorId: Long? = null,
    val repeat: String? = null,
)

@Dao
interface ItemDao {
    @Insert
    suspend fun insert(item: ItemEntity): Long

    @Insert
    suspend fun insertAll(items: List<ItemEntity>): List<Long>

    @Update
    suspend fun update(item: ItemEntity)

    @Query("SELECT * FROM items ORDER BY created_at DESC, id DESC")
    fun observeAll(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun byId(id: Long): ItemEntity?

    @Query("SELECT * FROM items WHERE kind = 'NOTE'")
    suspend fun notes(): List<ItemEntity>

    @Query("UPDATE items SET doc_uri = :docUri WHERE id = :id")
    suspend fun setDocUri(id: Long, docUri: String?)

    @Query("UPDATE items SET parent_id = NULL WHERE parent_id = :id")
    suspend fun detachChildren(id: Long)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteRow(id: Long)

    /** Les actions rattachées survivent à la note supprimée. */
    @Transaction
    suspend fun delete(id: Long) {
        detachChildren(id)
        deleteRow(id)
    }
}
