package dev.cairn.agent.shared.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.cairn.agent.domains.departure.DeparturePlanDao
import dev.cairn.agent.domains.departure.DeparturePlanEntity

@Database(
    entities = [
        PendingActionEntity::class,
        VaultFtsEntity::class,
        QueuedNotificationEntity::class,
        ScreenUsageLogEntity::class,
        DeparturePlanEntity::class,
    ],
    version = 3
)
abstract class CairnDatabase : RoomDatabase() {
    abstract fun pendingActionDao(): PendingActionDao
    abstract fun vaultFtsDao(): VaultFtsDao
    abstract fun queuedNotificationDao(): QueuedNotificationDao
    abstract fun screenUsageLogDao(): ScreenUsageLogDao
    abstract fun departurePlanDao(): DeparturePlanDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `queued_notifications` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`package_name` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`body` TEXT NOT NULL, " +
                        "`received_at` INTEGER NOT NULL, " +
                        "`digested` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `screen_usage_logs` (" +
                        "`date` TEXT NOT NULL, " +
                        "`package_name` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`minutes_used` INTEGER NOT NULL, " +
                        "`challenge_triggered_count` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`date`, `package_name`))"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `departure_plans` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`label` TEXT NOT NULL, " +
                        "`context_type` TEXT NOT NULL, " +
                        "`departure_time_millis` INTEGER NOT NULL, " +
                        "`wake_offset_min` INTEGER NOT NULL, " +
                        "`prep_offset_min` INTEGER NOT NULL, " +
                        "`final_offset_min` INTEGER NOT NULL, " +
                        "`checklist_csv` TEXT NOT NULL, " +
                        "`active` INTEGER NOT NULL)"
                )
            }
        }

        @Volatile private var instance: CairnDatabase? = null

        fun get(context: Context): CairnDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, CairnDatabase::class.java, "cairn_local.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                .also { instance = it }
        }
    }
}
