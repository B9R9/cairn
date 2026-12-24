package dev.cairn.agent.shared.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Room compare chaque table au schéma attendu à l'ouverture : une migration incomplète lève une exception. */
    @Test fun `la base de la version 3 s'ouvre sans perdre ses donnees`() = runTest {
        val file = context.getDatabasePath("migration.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val schema = JSONObject(File("schemas/${CairnDatabase::class.java.name}/3.json").readText())
                .getJSONObject("database")
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            old.execSQL("INSERT INTO pending_actions (type, payload_json, status, created_at) VALUES ('CALENDAR_EVENT', '{}', 'PENDING', 1)")
            old.version = 3
        }

        val db = Room.databaseBuilder(context, CairnDatabase::class.java, "migration.db")
            .addMigrations(*CairnDatabase.MIGRATIONS).build()
        try {
            assertEquals(1, db.pendingActionDao().observeByStatus(PendingActionStatus.PENDING).first().size)
            assertEquals(0, db.itemDao().observeAll().first().size)
        } finally {
            db.close()
        }
    }
}
