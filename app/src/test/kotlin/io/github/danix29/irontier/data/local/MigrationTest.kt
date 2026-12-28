package io.github.danix29.irontier.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Builds an old database from its exported schema, the same one that users had. */
    private fun createDatabase(version: Int, fill: SQLiteDatabase.() -> Unit) {
        val file = context.getDatabasePath(AppDatabase.FILE_NAME).apply { parentFile!!.mkdirs() }
        val schema = File("schemas/${AppDatabase::class.java.name}/$version.json").readText()
        val database = Json.parseToJsonElement(schema).jsonObject.getValue("database").jsonObject
        fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            database.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                val table = entity.text("tableName")
                db.execSQL(entity.text("createSql").replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach {
                    db.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            database.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.version = version
            db.fill()
        }
    }

    @Test
    fun `version 1 keeps its sessions and sets`() = runTest {
        createDatabase(version = 1) {
            execSQL("INSERT INTO workout_sessions (id, started_at, ended_at, check_in_id) VALUES (3, 1000, NULL, NULL)")
            execSQL(
                "INSERT INTO performed_sets (session_id, exercise_id, completed_at, body_weight_kg, weight_kg, reps, " +
                    "duration_seconds, rir) VALUES (3, 'bench_press', 2000, 80, 100, 5, 0, 1)",
            )
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.FILE_NAME).build()
        val session = database.workouts().observeActiveSession().first()!!.toDomain()

        assertEquals(3L, session.id)
        assertEquals("", session.title)
        assertEquals(100.0, database.workouts().getSets().single().weightKg, 0.0)
        database.close()
    }

    @Test
    fun `version 2 keeps its data and gains the tables of the online mode`() = runTest {
        createDatabase(version = 2) {
            execSQL("INSERT INTO workout_sessions (id, started_at, ended_at, check_in_id, title) VALUES (3, 1000, 5000, NULL, 'Torso')")
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.FILE_NAME).build()
        database.social().enqueue(SocialOutboxEntity(3))

        assertEquals("Torso", database.workouts().getSessions().single().toDomain().title)
        assertEquals(listOf(3L), database.social().pending())
        database.workouts().deleteSession(3)
        assertEquals("a deleted session is never sent", emptyList<Long>(), database.social().pending())
        database.close()
    }
}
