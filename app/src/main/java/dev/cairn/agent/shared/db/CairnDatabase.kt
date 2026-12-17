package dev.cairn.agent.shared.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [PendingActionEntity::class, VaultFtsEntity::class], version = 1)
abstract class CairnDatabase : RoomDatabase() {
    abstract fun pendingActionDao(): PendingActionDao
    abstract fun vaultFtsDao(): VaultFtsDao

    companion object {
        @Volatile private var instance: CairnDatabase? = null

        fun get(context: Context): CairnDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, CairnDatabase::class.java, "cairn_local.db"
            ).build().also { instance = it }
        }
    }
}
