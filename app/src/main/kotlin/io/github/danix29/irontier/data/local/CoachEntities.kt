package io.github.danix29.irontier.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.nutrition.MealSlot
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** exercise_id has no foreign key, for the same reason as in performed_sets. */
@Entity(tableName = "baseline_marks")
internal data class BaselineMarkEntity(
    @PrimaryKey @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "recorded_at") val recordedAt: Instant,
    @ColumnInfo(name = "weight_kg") val weightKg: Double,
    val reps: Int,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int,
    val variant: CalisthenicsVariant?,
)

/**
 * Gyms of the user and built-in ones they have changed; the rest live in the code.
 *
 * @property body the whole gym as JSON, because it is always read and written at once.
 */
@Entity(tableName = "gym_profiles")
internal data class GymProfileEntity(@PrimaryKey val id: String, val body: String)

@Entity(tableName = "occupancy_reports", indices = [Index("gym_id")])
internal data class OccupancyReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "gym_id") val gymId: String,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: DayOfWeek,
    val hour: Int,
    val level: OccupancyLevel,
    @ColumnInfo(name = "reported_at") val reportedAt: Instant,
)

internal data class NutrientColumns(
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fiber: Double,
)

/** @property searchName normalised, so that searching ignores accents. */
@Entity(tableName = "foods", indices = [Index("search_name")])
internal data class FoodEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "search_name") val searchName: String,
    @Embedded val per100g: NutrientColumns,
    @ColumnInfo(name = "portion_grams") val portionGrams: Double,
    @ColumnInfo(name = "portion_label") val portionLabel: String,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean,
)

/** food_id has no foreign key: deleting a food must not erase the diary. */
@Entity(tableName = "food_entries", indices = [Index("date")])
internal data class FoodEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val date: LocalDate,
    val slot: MealSlot,
    @ColumnInfo(name = "food_id") val foodId: String?,
    val name: String,
    val grams: Double,
    @Embedded val nutrients: NutrientColumns,
    @ColumnInfo(name = "logged_at") val loggedAt: Instant,
)

@Entity(tableName = "water_entries", indices = [Index("date")])
internal data class WaterEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val date: LocalDate,
    val milliliters: Int,
    @ColumnInfo(name = "logged_at") val loggedAt: Instant,
)

@Entity(tableName = "meals")
internal data class MealEntity(@PrimaryKey(autoGenerate = true) val id: Long, val name: String)

@Entity(
    tableName = "meal_items",
    primaryKeys = ["meal_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = MealEntity::class,
            parentColumns = ["id"],
            childColumns = ["meal_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FoodEntity::class,
            parentColumns = ["id"],
            childColumns = ["food_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("food_id")],
)
internal data class MealItemEntity(
    @ColumnInfo(name = "meal_id") val mealId: Long,
    val position: Int,
    @ColumnInfo(name = "food_id") val foodId: String,
    val grams: Double,
)

internal data class MealWithItems(
    @Embedded val meal: MealEntity,
    @Relation(parentColumn = "id", entityColumn = "meal_id") val items: List<MealItemEntity>,
)
