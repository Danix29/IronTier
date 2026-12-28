package io.github.danix29.irontier.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.nutrition.FoodCatalog
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun `version 3 keeps its data and gains marks, gyms and nutrition`() = runTest {
        createDatabase(version = 3) {
            execSQL("INSERT INTO workout_sessions (id, started_at, ended_at, check_in_id, title) VALUES (3, 1000, 5000, NULL, 'Torso')")
            execSQL("INSERT INTO session_exercises VALUES (3, 0, 'bench_press', 3, 6, 10, 2, 120)")
            execSQL("INSERT INTO routines (id, name) VALUES (4, 'Brazo')")
            execSQL(
                "INSERT INTO exercises (id, name, mechanic, equipment, load_type, stimulus, bodyweight_fraction, standard, " +
                    "min_experience, is_custom) VALUES ('mine', 'Mío', 'ISOLATION', 'CABLE', 'EXTERNAL', '{\"BICEPS\":1.0}', 0, NULL, " +
                    "'BEGINNER', 1)",
            )
            execSQL("INSERT INTO routine_exercises VALUES (4, 0, 'mine', 4, 8, 12, 1, 90)")
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.FILE_NAME).build()

        assertEquals(
            listOf(RoutineExercise("bench_press", 3, SetTarget(6..10, 2), 120)),
            database.workouts().getSessions().single().toDomain().exercises,
        )
        assertEquals(
            listOf(RoutineExercise("mine", 4, SetTarget(8..12, 1), 90)),
            database.routines().getAll().single().toDomain().exercises,
        )
        val exercises = database.exercises().getAll().map { it.toDomain() }
        assertEquals(ExerciseCatalog.exercises.toSet(), exercises.filterNot { it.isCustom }.toSet())
        assertEquals(listOf("mine"), exercises.filter { it.isCustom }.map { it.id })
        assertEquals(FoodCatalog.foods.toSet(), database.foods().observeAll().first().map { it.toDomain() }.toSet())
        assertEquals(emptyList<BaselineMarkEntity>(), database.baselines().getAll())
        database.close()
    }

    @Test
    fun `version 4 keeps its data and gains the indexes of the history`() = runTest {
        createDatabase(version = 4) {
            execSQL("INSERT INTO workout_sessions (id, started_at, ended_at, check_in_id, title) VALUES (3, 1000, 5000, NULL, 'Torso')")
            execSQL(
                "INSERT INTO performed_sets (session_id, exercise_id, completed_at, body_weight_kg, weight_kg, reps, " +
                    "duration_seconds, rir) VALUES (3, 'bench_press', 2000, 80, 100, 5, 0, 1)",
            )
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.FILE_NAME).build()

        assertEquals(1, database.workouts().getSetsOf("bench_press").size)
        val indexes = database.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { rows ->
            buildSet { while (rows.moveToNext()) add(rows.getString(0)) }
        }
        assertTrue("$indexes", "index_performed_sets_exercise_id_completed_at" in indexes)
        assertTrue("$indexes", "index_workout_sessions_ended_at_started_at" in indexes)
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
