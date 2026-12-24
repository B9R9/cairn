package dev.cairn.agent.domains.sharing

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.cairn.agent.domains.items.ItemEntity
import kotlinx.coroutines.flow.Flow

/** Identifiant du propriétaire du téléphone dans [ItemPersonEntity] : il n'a pas de ligne dans `people`. */
const val ME = 0L

enum class PersonRole {
    /** L'item change quelque chose pour cette personne, sans rien lui demander. */
    CONCERNED,
    /** L'item ne peut pas avancer sans elle : une réponse est attendue. */
    NEEDED,
}

enum class Response { PENDING, ACCEPTED, DECLINED }

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Autres façons de la nommer, séparées par des virgules : « ma sœur, Lili ». */
    val nicknames: String = "",
)

@Entity(
    tableName = "item_people",
    primaryKeys = ["item_id", "person_id"],
    foreignKeys = [
        ForeignKey(ItemEntity::class, parentColumns = ["id"], childColumns = ["item_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ItemPersonEntity(
    @ColumnInfo(name = "item_id") val itemId: Long,
    /** [ME] ou un identifiant de [PersonEntity]. */
    @ColumnInfo(name = "person_id") val personId: Long,
    val role: PersonRole,
    val response: Response = Response.PENDING,
)

@Dao
interface SharingDao {
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE")
    fun observePeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people")
    suspend fun people(): List<PersonEntity>

    @Upsert
    suspend fun savePerson(person: PersonEntity)

    @Query("SELECT * FROM item_people")
    fun observeLinks(): Flow<List<ItemPersonEntity>>

    @Query("SELECT * FROM item_people WHERE item_id = :itemId")
    suspend fun links(itemId: Long): List<ItemPersonEntity>

    @Insert
    suspend fun insertLinks(links: List<ItemPersonEntity>)

    @Query("DELETE FROM item_people WHERE item_id = :itemId")
    suspend fun deleteLinks(itemId: Long)

    @Transaction
    suspend fun replaceLinks(itemId: Long, links: List<ItemPersonEntity>) {
        deleteLinks(itemId)
        insertLinks(links)
    }

    @Query("UPDATE item_people SET response = :response WHERE item_id = :itemId AND person_id = :personId AND role = 'NEEDED'")
    suspend fun respond(itemId: Long, personId: Long, response: Response)

    @Query(
        "DELETE FROM item_people WHERE person_id = :personId OR " +
            "(person_id = $ME AND item_id IN (SELECT id FROM items WHERE author_id = :personId))"
    )
    suspend fun deleteLinksOf(personId: Long)

    @Query("UPDATE items SET author_id = NULL WHERE author_id = :personId")
    suspend fun forgetAuthor(personId: Long)

    @Query("DELETE FROM people WHERE id = :personId")
    suspend fun deletePersonRow(personId: Long)

    /** Les items reçus de cette personne restent et deviennent les tiens. */
    @Transaction
    suspend fun deletePerson(personId: Long) {
        deleteLinksOf(personId)
        forgetAuthor(personId)
        deletePersonRow(personId)
    }
}
