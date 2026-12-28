package io.github.danix29.irontier.data.repository

import io.github.danix29.irontier.data.local.BaselineDao
import io.github.danix29.irontier.data.local.DiaryDao
import io.github.danix29.irontier.data.local.FoodDao
import io.github.danix29.irontier.data.local.GymDao
import io.github.danix29.irontier.data.local.toDomain
import io.github.danix29.irontier.data.local.toEntity
import io.github.danix29.irontier.data.local.toItemEntities
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.social.CommunityCrowd
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.FoodSearch
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class RoomBaselineRepository @Inject constructor(private val dao: BaselineDao) : BaselineRepository {
    override val marks: Flow<List<BaselineMark>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveMark(mark: BaselineMark) = dao.save(listOf(mark.toEntity()))

    override suspend fun deleteMark(exerciseId: String) = dao.delete(exerciseId)
}

internal class RoomGymProfileRepository @Inject constructor(
    private val dao: GymDao,
    private val preferences: UserPreferencesStore,
    private val crowd: CommunityCrowd,
) : GymProfileRepository {
    /** Built-in gyms come from the code unless the user has changed them. */
    override val gyms: Flow<List<GymProfile>> = dao.observeAll().distinctUntilChanged().map { rows ->
        val saved = rows.mapNotNull { it.toDomain() }.associateBy { it.id }
        val builtIn = GymCatalog.gyms.map { saved[it.id] ?: it }
        builtIn + saved.values.filter { gym -> builtIn.none { it.id == gym.id } }.sortedBy { it.name }
    }

    override val activeGym: Flow<GymProfile> = combine(gyms, preferences.activeGymId) { gyms, id ->
        gyms.firstOrNull { it.id == id } ?: gyms.first()
    }.distinctUntilChanged()

    override val occupancyReports: Flow<List<OccupancyReport>> =
        dao.observeReports().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveGym(gym: GymProfile) = dao.save(listOf(gym.toEntity()))

    override suspend fun deleteGym(id: String) = dao.delete(id)

    override suspend fun selectGym(id: String) = preferences.saveActiveGym(id)

    override val sharedOccupancy: Flow<List<SharedOccupancy>> = crowd.shared

    override suspend fun addReport(report: OccupancyReport) {
        dao.insertReports(listOf(report.toEntity()))
        crowd.contribute(report)
    }
}

internal class RoomFoodRepository @Inject constructor(private val dao: FoodDao) : FoodRepository {
    override val foods: Flow<List<Food>> = dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    /** The database narrows it down by the longest word and the domain ranks the few that are left. */
    override suspend fun search(query: String, limit: Int): List<Food> {
        val longest = FoodSearch.normalize(query).split(' ').maxBy { it.length }
        return FoodSearch.search(dao.withWord(longest).map { it.toDomain() }, query, limit)
    }

    override suspend fun recentFoods(limit: Int): List<Food> = dao.recent(limit).map { it.toDomain() }

    override suspend fun saveFood(food: Food) = dao.saveCustom(food.toEntity())

    override suspend fun deleteFood(id: String) = dao.deleteCustom(id)
}

internal class RoomDiaryRepository @Inject constructor(
    private val dao: DiaryDao,
    private val preferences: UserPreferencesStore,
) : DiaryRepository {
    override fun entriesOn(date: LocalDate): Flow<List<FoodEntry>> =
        dao.observeEntries(date).distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun log(entries: List<FoodEntry>) = dao.insertEntries(entries.map { it.toEntity() })

    override suspend fun deleteEntry(id: Long) = dao.deleteEntry(id)

    override val meals: Flow<List<SavedMeal>> =
        dao.observeMeals().distinctUntilChanged().map { rows -> rows.filter { it.items.isNotEmpty() }.map { it.toDomain() } }

    override suspend fun saveMeal(meal: SavedMeal) = dao.saveMeal(meal.toEntity(), meal.toItemEntities())

    override suspend fun deleteMeal(id: Long) = dao.deleteMeal(id)

    override fun waterOn(date: LocalDate): Flow<Int> = dao.observeWater(date).distinctUntilChanged()

    override suspend fun addWater(entry: WaterEntry) = dao.insertWater(listOf(entry.toEntity()))

    override suspend fun undoWater(date: LocalDate) = dao.deleteLastWater(date)

    override val waterAdjustmentMl: Flow<Int> = preferences.waterAdjustmentMl

    override suspend fun saveWaterAdjustment(milliliters: Int) = preferences.saveWaterAdjustment(milliliters)
}
