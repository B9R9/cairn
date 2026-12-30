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
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Room compare chaque table au schéma attendu à l'ouverture : une migration incomplète lève une exception. */
    @Test fun `la base de la version 3 s'ouvre sans perdre ses donnees`() = open(version = 3) { db ->
        assertEquals(0, db.itemDao().observeAll().first().size)
    }

    @Test fun `les items de la version 4 restent prives`() = open(
        version = 4,
        "INSERT INTO items (kind, title, details, importance, due_has_time, done, source, created_at, updated_at) " +
            "VALUES ('ACTION', 'Appeler Paul', '', 'NORMAL', 0, 0, 'MANUAL', 1, 1)",
    ) { db ->
        val item = db.itemDao().observeAll().first().single()
        assertEquals("Appeler Paul", item.title)
        assertFalse(item.shared)
        assertEquals(0, db.sharingDao().people().size)
    }

    @Test fun `les actions de la version 5 ne se repetent pas`() = open(
        version = 5,
        "INSERT INTO items (kind, title, details, importance, due_has_time, done, source, created_at, updated_at) " +
            "VALUES ('ACTION', 'Appeler Paul', '', 'NORMAL', 0, 0, 'MANUAL', 1, 1)",
    ) { db ->
        assertEquals(null, db.itemDao().observeAll().first().single().repeat)
    }

    private fun open(version: Int, vararg inserts: String, check: suspend (CairnDatabase) -> Unit) = runTest {
        val file = context.getDatabasePath("migration.db").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val schema = JSONObject(File("schemas/${CairnDatabase::class.java.name}/$version.json").readText())
                .getJSONObject("database")
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                val name = table.getString("tableName")
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = table.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    old.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            old.execSQL("INSERT INTO pending_actions (type, payload_json, status, created_at) VALUES ('CALENDAR_EVENT', '{}', 'PENDING', 1)")
            inserts.forEach(old::execSQL)
            old.version = version
        }

        val db = Room.databaseBuilder(context, CairnDatabase::class.java, "migration.db")
            .addMigrations(*CairnDatabase.MIGRATIONS).build()
        try {
            assertEquals(1, db.pendingActionDao().observeByStatus(PendingActionStatus.PENDING).first().size)
            check(db)
        } finally {
            db.close()
        }
    }
}
