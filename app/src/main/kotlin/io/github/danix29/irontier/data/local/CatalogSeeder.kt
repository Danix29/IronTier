package io.github.danix29.irontier.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.nutrition.FoodCatalog
import io.github.danix29.irontier.domain.nutrition.FoodSearch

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
        FoodCatalog.foods.forEach { food ->
            db.insertOrUpdate(
                table = "foods",
                id = food.id,
                values = ContentValues().apply {
                    put("id", food.id)
                    put("name", food.name)
                    put("search_name", FoodSearch.normalize(food.name))
                    put("kcal", food.per100g.kcal)
                    put("protein", food.per100g.protein)
                    put("carbs", food.per100g.carbs)
                    put("fat", food.per100g.fat)
                    put("fiber", food.per100g.fiber)
                    put("portion_grams", food.portionGrams)
                    put("portion_label", food.portionLabel)
                    put("is_custom", food.isCustom)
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
