package io.github.danix29.irontier.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
internal interface BaselineDao {
    @Query("SELECT * FROM baseline_marks ORDER BY exercise_id")
    fun observeAll(): Flow<List<BaselineMarkEntity>>

    @Query("SELECT * FROM baseline_marks ORDER BY exercise_id")
    suspend fun getAll(): List<BaselineMarkEntity>

    @Upsert
    suspend fun save(marks: List<BaselineMarkEntity>)

    @Query("DELETE FROM baseline_marks WHERE exercise_id = :exerciseId")
    suspend fun delete(exerciseId: String)

    @Query("DELETE FROM baseline_marks")
    suspend fun deleteAll()
}

@Dao
internal interface GymDao {
    @Query("SELECT * FROM gym_profiles ORDER BY id")
    fun observeAll(): Flow<List<GymProfileEntity>>

    @Query("SELECT * FROM gym_profiles ORDER BY id")
    suspend fun getAll(): List<GymProfileEntity>

    @Upsert
    suspend fun save(gyms: List<GymProfileEntity>)

    @Query("DELETE FROM gym_profiles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM gym_profiles")
    suspend fun deleteAll()

    /** Only the latest: at three visits a week they are years, and the old ones no longer count for anything. */
    @Query(
        "SELECT * FROM (SELECT * FROM occupancy_reports ORDER BY reported_at DESC, id DESC LIMIT 1000) " +
            "ORDER BY reported_at, id",
    )
    fun observeReports(): Flow<List<OccupancyReportEntity>>

    @Query("SELECT * FROM occupancy_reports ORDER BY reported_at, id")
    suspend fun getReports(): List<OccupancyReportEntity>

    @Insert
    suspend fun insertReports(reports: List<OccupancyReportEntity>)

    @Query("DELETE FROM occupancy_reports")
    suspend fun deleteAllReports()
}

@Dao
internal abstract class FoodDao {
    @Query("SELECT * FROM foods ORDER BY search_name")
    abstract fun observeAll(): Flow<List<FoodEntity>>

    /** @param word a single normalised word; ranking and further words are up to the domain. */
    @Query("SELECT * FROM foods WHERE instr(search_name, :word) > 0")
    abstract suspend fun withWord(word: String): List<FoodEntity>

    @Query(
        "SELECT foods.* FROM foods JOIN (SELECT food_id, MAX(id) AS latest FROM food_entries " +
            "WHERE food_id IS NOT NULL GROUP BY food_id) ON food_id = foods.id ORDER BY latest DESC LIMIT :limit",
    )
    abstract suspend fun recent(limit: Int): List<FoodEntity>

    @Query("SELECT * FROM foods WHERE is_custom = 1 ORDER BY id")
    abstract suspend fun getCustom(): List<FoodEntity>

    @Query("SELECT is_custom FROM foods WHERE id = :id")
    protected abstract suspend fun isCustom(id: String): Boolean?

    @Upsert
    protected abstract suspend fun upsert(food: FoodEntity)

    @Transaction
    open suspend fun saveCustom(food: FoodEntity) {
        require(food.isCustom && isCustom(food.id) != false) { "built-in foods are read-only: ${food.id}" }
        upsert(food)
    }

    @Insert
    abstract suspend fun insertAll(foods: List<FoodEntity>)

    @Query("DELETE FROM foods WHERE id = :id AND is_custom = 1")
    protected abstract suspend fun deleteFood(id: String)

    @Query("DELETE FROM meals WHERE id NOT IN (SELECT meal_id FROM meal_items)")
    protected abstract suspend fun deleteEmptyMeals()

    /** A favourite meal without any food left makes no sense. */
    @Transaction
    open suspend fun deleteCustom(id: String) {
        deleteFood(id)
        deleteEmptyMeals()
    }

    @Query("DELETE FROM foods WHERE is_custom = 1")
    abstract suspend fun deleteAllCustom()
}

@Dao
internal abstract class DiaryDao {
    @Query("SELECT * FROM food_entries WHERE date = :date ORDER BY id")
    abstract fun observeEntries(date: LocalDate): Flow<List<FoodEntryEntity>>

    @Query("SELECT * FROM food_entries ORDER BY id")
    abstract suspend fun getEntries(): List<FoodEntryEntity>

    @Insert
    abstract suspend fun insertEntries(entries: List<FoodEntryEntity>)

    @Query("DELETE FROM food_entries WHERE id = :id")
    abstract suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM food_entries")
    abstract suspend fun deleteAllEntries()

    @Query("SELECT COALESCE(SUM(milliliters), 0) FROM water_entries WHERE date = :date")
    abstract fun observeWater(date: LocalDate): Flow<Int>

    @Query("SELECT * FROM water_entries ORDER BY id")
    abstract suspend fun getWater(): List<WaterEntryEntity>

    @Insert
    abstract suspend fun insertWater(entries: List<WaterEntryEntity>)

    @Query("DELETE FROM water_entries WHERE id = (SELECT MAX(id) FROM water_entries WHERE date = :date)")
    abstract suspend fun deleteLastWater(date: LocalDate)

    @Query("DELETE FROM water_entries")
    abstract suspend fun deleteAllWater()

    @Transaction
    @Query("SELECT * FROM meals ORDER BY name, id")
    abstract fun observeMeals(): Flow<List<MealWithItems>>

    @Transaction
    @Query("SELECT * FROM meals ORDER BY id")
    abstract suspend fun getMeals(): List<MealWithItems>

    @Insert
    protected abstract suspend fun insertMeal(meal: MealEntity): Long

    @Insert
    protected abstract suspend fun insertItems(items: List<MealItemEntity>)

    @Query("DELETE FROM meals WHERE id = :id")
    abstract suspend fun deleteMeal(id: Long)

    @Query("DELETE FROM meals")
    abstract suspend fun deleteAllMeals()

    /** Creates the meal, or replaces the one with the same id. */
    @Transaction
    open suspend fun saveMeal(meal: MealEntity, items: List<MealItemEntity>) {
        deleteMeal(meal.id)
        val id = insertMeal(meal)
        insertItems(items.map { it.copy(mealId = id) })
    }
}
