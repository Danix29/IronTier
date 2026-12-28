package io.github.danix29.irontier.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.MobilityCatalog

/**
 * Writes the built-in catalog. It is idempotent, so a migration can call it again when the catalog changes.
 *
 * It avoids INSERT OR REPLACE because replacing a row deletes it first, which would cascade into user routines.
 */
internal object CatalogSeeder {
    private val converters = Converters()

    fun seed(db: SupportSQLiteDatabase) {
        ExerciseCatalog.exercises.forEach { exercise ->
            db.insertOrUpdate(
                table = "exercises",
                id = exercise.id,
                values = ContentValues().apply {
                    put("id", exercise.id)
                    put("name", exercise.name)
                    put("mechanic", exercise.mechanic.name)
                    put("equipment", exercise.equipment.name)
                    put("load_type", exercise.loadType.name)
                    put("stimulus", converters.stimulusToJson(exercise.stimulus))
                    put("bodyweight_fraction", exercise.bodyweightFraction)
                    put("standard", converters.standardToJson(exercise.standard))
                    put("min_experience", exercise.minExperience.name)
                    put("is_custom", exercise.isCustom)
                },
            )
        }
        MobilityCatalog.drills.forEach { drill ->
            db.insertOrUpdate(
                table = "mobility_drills",
                id = drill.id,
                values = ContentValues().apply {
                    put("id", drill.id)
                    put("name", drill.name)
                    put("prescription", drill.prescription)
                    put("muscles", converters.musclesToJson(drill.muscles))
                },
            )
        }
    }

    private fun SupportSQLiteDatabase.insertOrUpdate(table: String, id: String, values: ContentValues) {
        val updated = update(table, SQLiteDatabase.CONFLICT_ABORT, values, "id = ?", arrayOf(id))
        if (updated == 0) insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
    }
}
