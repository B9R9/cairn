package dev.cairn.agent.shared.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Notification reçue et mise en attente pour le digest groupé. */
@Entity(tableName = "queued_notifications")
data class QueuedNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "package_name") val packageName: String,
    val title: String,
    val body: String,
    @ColumnInfo(name = "received_at") val receivedAt: Long,
    val digested: Boolean = false,
)

@Dao
interface QueuedNotificationDao {
    @Insert
    suspend fun insert(notification: QueuedNotificationEntity): Long

    @Query("SELECT * FROM queued_notifications WHERE digested = 0 ORDER BY received_at ASC")
    fun observePending(): Flow<List<QueuedNotificationEntity>>

    @Query("SELECT * FROM queued_notifications WHERE digested = 0 ORDER BY received_at ASC")
    suspend fun pending(): List<QueuedNotificationEntity>

    @Query("UPDATE queued_notifications SET digested = 1 WHERE id IN (:ids)")
    suspend fun markDigested(ids: List<Long>)

    @Query("DELETE FROM queued_notifications WHERE received_at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("SELECT COUNT(*) FROM queued_notifications WHERE digested = 0")
    suspend fun pendingCount(): Int
}

/** Log journalier de temps d'écran par application. Clé primaire composite (date, package_name). */
@Entity(tableName = "screen_usage_logs", primaryKeys = ["date", "package_name"])
data class ScreenUsageLogEntity(
    val date: String,
    @ColumnInfo(name = "package_name") val packageName: String,
    val category: String,
    @ColumnInfo(name = "minutes_used") val minutesUsed: Int,
    @ColumnInfo(name = "challenge_triggered_count") val challengeTriggeredCount: Int = 0,
)

@Dao
interface ScreenUsageLogDao {
    @Insert
    suspend fun upsert(log: ScreenUsageLogEntity)

    @Query("SELECT * FROM screen_usage_logs WHERE date = :date ORDER BY minutes_used DESC")
    suspend fun byDate(date: String): List<ScreenUsageLogEntity>

    @Query("SELECT * FROM screen_usage_logs WHERE date = :date ORDER BY minutes_used DESC")
    fun observeByDate(date: String): Flow<List<ScreenUsageLogEntity>>

    @Query("SELECT * FROM screen_usage_logs WHERE date = :date AND package_name = :packageName")
    suspend fun byDateAndPackage(date: String, packageName: String): ScreenUsageLogEntity?

    @Query("UPDATE screen_usage_logs SET minutes_used = :minutes, challenge_triggered_count = :count WHERE date = :date AND package_name = :packageName")
    suspend fun updateUsage(date: String, packageName: String, minutes: Int, count: Int)

    @Query("UPDATE screen_usage_logs SET challenge_triggered_count = challenge_triggered_count + 1 WHERE date = :date AND package_name = :packageName")
    suspend fun incrementChallenge(date: String, packageName: String)

    @Query("DELETE FROM screen_usage_logs WHERE date < :cutoff")
    suspend fun deleteOlderThan(cutoff: String)
}
