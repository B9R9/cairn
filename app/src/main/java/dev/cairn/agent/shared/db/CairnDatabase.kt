package dev.cairn.agent.shared.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.cairn.agent.domains.departure.DeparturePlanDao
import dev.cairn.agent.domains.departure.DeparturePlanEntity
import dev.cairn.agent.domains.items.ItemDao
import dev.cairn.agent.domains.items.ItemEntity

@Database(
    entities = [
        PendingActionEntity::class,
        VaultFtsEntity::class,
        QueuedNotificationEntity::class,
        ScreenUsageLogEntity::class,
        DeparturePlanEntity::class,
        ItemEntity::class,
    ],
    version = 4
)
abstract class CairnDatabase : RoomDatabase() {
    abstract fun pendingActionDao(): PendingActionDao
    abstract fun vaultFtsDao(): VaultFtsDao
    abstract fun queuedNotificationDao(): QueuedNotificationDao
    abstract fun screenUsageLogDao(): ScreenUsageLogDao
    abstract fun departurePlanDao(): DeparturePlanDao
    abstract fun itemDao(): ItemDao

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

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`details` TEXT NOT NULL, " +
                        "`importance` TEXT NOT NULL, " +
                        "`due_at` INTEGER, " +
                        "`due_has_time` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL, " +
                        "`parent_id` INTEGER, " +
                        "`source` TEXT NOT NULL, " +
                        "`doc_uri` TEXT, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_parent_id` ON `items` (`parent_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_due_at` ON `items` (`due_at`)")
            }
        }

        internal val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

        @Volatile private var instance: CairnDatabase? = null

        fun get(context: Context): CairnDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, CairnDatabase::class.java, "cairn_local.db"
            )
                .addMigrations(*MIGRATIONS)
                .build()
                .also { instance = it }
        }
    }
}
