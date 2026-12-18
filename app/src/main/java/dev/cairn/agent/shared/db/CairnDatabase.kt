package dev.cairn.agent.shared.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PendingActionEntity::class,
        VaultFtsEntity::class,
        QueuedNotificationEntity::class,
        ScreenUsageLogEntity::class,
    ],
    version = 2
)
abstract class CairnDatabase : RoomDatabase() {
    abstract fun pendingActionDao(): PendingActionDao
    abstract fun vaultFtsDao(): VaultFtsDao
    abstract fun queuedNotificationDao(): QueuedNotificationDao
    abstract fun screenUsageLogDao(): ScreenUsageLogDao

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

        @Volatile private var instance: CairnDatabase? = null

        fun get(context: Context): CairnDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, CairnDatabase::class.java, "cairn_local.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
                .also { instance = it }
        }
    }
}
