package dev.cairn.agent.shared.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

enum class PendingActionType { MAIL_DRAFT, CALENDAR_EVENT, RECEIPT_ENTRY }

enum class PendingActionStatus { PENDING, CONFIRMED, REJECTED }

/** Action préparée par Cairn, jamais exécutée sans validation explicite. */
@Entity(tableName = "pending_actions")
data class PendingActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: PendingActionType,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    val status: PendingActionStatus = PendingActionStatus.PENDING,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Dao
interface PendingActionDao {
    @Insert
    suspend fun insert(action: PendingActionEntity): Long

    @Query("SELECT * FROM pending_actions WHERE status = :status ORDER BY created_at DESC, id DESC")
    fun observeByStatus(status: PendingActionStatus): Flow<List<PendingActionEntity>>

    @Query("SELECT status FROM pending_actions WHERE id = :id")
    suspend fun statusOf(id: Long): PendingActionStatus?

    @Query("UPDATE pending_actions SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: PendingActionStatus)

    @Query("UPDATE pending_actions SET payload_json = :payloadJson WHERE id = :id")
    suspend fun updatePayload(id: Long, payloadJson: String)

    @Query("DELETE FROM pending_actions WHERE id = :id")
    suspend fun delete(id: Long)
}
