package io.github.danix29.irontier.data.repository

import io.github.danix29.irontier.data.CUSTOM_FOOD
import io.github.danix29.irontier.data.DAY
import io.github.danix29.irontier.data.FOOD_ENTRY
import io.github.danix29.irontier.data.MY_GYM
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PULL_UP_MARK
import io.github.danix29.irontier.data.REPORT
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.data.inMemoryDatabase
import io.github.danix29.irontier.data.local.CatalogSeeder
import io.github.danix29.irontier.data.local.GymProfileEntity
import io.github.danix29.irontier.data.local.toEntity
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.social.CommunityCrowd
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.nutrition.FoodCatalog
import io.github.danix29.irontier.domain.nutrition.FoodSearch
import io.github.danix29.irontier.domain.nutrition.MealItem
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CoachRepositoriesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val database = inMemoryDatabase()
    private val preferences by lazy { UserPreferencesStore(dataStoreIn(folder.root)) }
    private val baselines = RoomBaselineRepository(database.baselines())
    private val offline = object : CommunityCrowd {
        override val shared = flowOf(emptyList<SharedOccupancy>())
        override suspend fun contribute(report: OccupancyReport) = Unit
    }
    private val gyms by lazy { RoomGymProfileRepository(database.gyms(), preferences, offline) }
    private val foods = RoomFoodRepository(database.foods())
    private val diary by lazy { RoomDiaryRepository(database.diary(), preferences) }

    @After
    fun close() = database.close()

    @Test
    fun `there is one mark per exercise and the last one wins`() = runTest {
        baselines.saveMark(PULL_UP_MARK.copy(reps = 3))
        baselines.saveMark(PULL_UP_MARK)
        assertEquals(listOf(PULL_UP_MARK), baselines.marks.first())

        baselines.deleteMark("pull_up")
        assertEquals(emptyList<Any>(), baselines.marks.first())
    }

    @Test
    fun `Basic-Fit is there from the first day and is the active gym`() = runTest {
        assertEquals(listOf(GymCatalog.BASIC_FIT_HILADOS), gyms.gyms.first())
        assertEquals(GymCatalog.BASIC_FIT_HILADOS, gyms.activeGym.first())
    }

    @Test
    fun `a changed built-in gym keeps the changes until it is restored`() = runTest {
        val changed = GymCatalog.BASIC_FIT_HILADOS.copy(stations = mapOf(Station.DUMBBELLS to 2))
        gyms.saveGym(changed)
        CatalogSeeder.seed(database.openHelper.writableDatabase)
        assertEquals(listOf(changed), gyms.gyms.first())

        gyms.deleteGym(changed.id)
        assertEquals(listOf(GymCatalog.BASIC_FIT_HILADOS), gyms.gyms.first())
    }

    @Test
    fun `deleting the active gym goes back to the first one`() = runTest {
        gyms.saveGym(MY_GYM)
        gyms.selectGym(MY_GYM.id)
        assertEquals(MY_GYM, gyms.activeGym.first())

        gyms.deleteGym(MY_GYM.id)
        assertEquals(GymCatalog.BASIC_FIT_HILADOS, gyms.activeGym.first())
    }

    @Test
    fun `a damaged gym is skipped instead of crashing`() = runTest {
        database.gyms().save(listOf(GymProfileEntity("broken", "{}"), GymProfileEntity("worse", "no")))

        assertEquals(listOf(GymCatalog.BASIC_FIT_HILADOS), gyms.gyms.first())
    }

    @Test
    fun `only the latest thousand reports are read, because older ones weigh nothing`() = runTest {
        database.gyms().insertReports(List(1_010) { REPORT.copy(reportedAt = NOW.plusSeconds(it.toLong())).toEntity() })

        val read = gyms.occupancyReports.first()

        assertEquals(1_000, read.size)
        assertEquals(NOW.plusSeconds(10) to NOW.plusSeconds(1_009), read.first().reportedAt to read.last().reportedAt)
    }

    @Test
    fun `reports are kept in order`() = runTest {
        gyms.addReport(REPORT.copy(reportedAt = NOW.plusSeconds(60)))
        gyms.addReport(REPORT)

        assertEquals(listOf(NOW, NOW.plusSeconds(60)), gyms.occupancyReports.first().map { it.reportedAt })
    }

    @Test
    fun `the search in the database finds the same as the domain`() = runTest {
        foods.saveFood(CUSTOM_FOOD)
        val all = foods.foods.first()
        assertEquals((FoodCatalog.foods + CUSTOM_FOOD).toSet(), all.toSet())

        listOf("platano", "PECHUGA pollo", "  arroz ", "abuela", "x'; DROP TABLE foods", "100%", "").forEach { query ->
            assertEquals(query, FoodSearch.search(all, query, 20).toSet(), foods.search(query, 20).toSet())
        }
    }

    @Test
    fun `recent foods come newest first and without repetitions`() = runTest {
        val (rice, egg) = FoodCatalog.foods.take(2)
        diary.log(listOf(rice, egg, rice).map { FOOD_ENTRY.copy(foodId = it.id) })

        assertEquals(listOf(rice, egg), foods.recentFoods(5))
        assertEquals(listOf(rice), foods.recentFoods(1))
    }

    @Test
    fun `built-in foods are read-only`() = runTest {
        val builtIn = FoodCatalog.foods.first()

        val attempt = runCatching { foods.saveFood(builtIn.copy(name = "Otro", isCustom = true)) }

        assertTrue(attempt.exceptionOrNull() is IllegalArgumentException)
        foods.deleteFood(builtIn.id)
        assertTrue(builtIn in foods.foods.first())
    }

    @Test
    fun `deleting a food keeps the diary and cleans the meals`() = runTest {
        val rice = FoodCatalog.foods.first()
        foods.saveFood(CUSTOM_FOOD)
        diary.log(listOf(FOOD_ENTRY))
        diary.saveMeal(SavedMeal("Mixta", listOf(MealItem(CUSTOM_FOOD.id, 80.0), MealItem(rice.id, 100.0))))
        diary.saveMeal(SavedMeal("Solo bizcocho", listOf(MealItem(CUSTOM_FOOD.id, 80.0))))

        foods.deleteFood(CUSTOM_FOOD.id)

        assertEquals(CUSTOM_FOOD.name, diary.entriesOn(DAY).first().single().name)
        val meal = diary.meals.first().single()
        assertEquals("Mixta", meal.name)
        assertEquals(listOf(MealItem(rice.id, 100.0)), meal.items)
    }

    @Test
    fun `each day has its own food`() = runTest {
        diary.log(listOf(FOOD_ENTRY, FOOD_ENTRY.copy(date = DAY.minusDays(1), name = "Ayer")))

        val today = diary.entriesOn(DAY).first().single()
        assertEquals(FOOD_ENTRY, today.copy(id = 0))
        diary.deleteEntry(today.id)
        assertEquals(emptyList<Any>(), diary.entriesOn(DAY).first())
        assertEquals("Ayer", diary.entriesOn(DAY.minusDays(1)).first().single().name)
    }

    @Test
    fun `a meal can be edited without changing its identity`() = runTest {
        val (rice, egg) = FoodCatalog.foods.take(2)
        diary.saveMeal(SavedMeal("Cena", listOf(MealItem(rice.id, 100.0), MealItem(egg.id, 60.0))))
        val saved = diary.meals.first().single()

        diary.saveMeal(saved.copy(name = "Cena ligera", items = saved.items.reversed()))
        assertEquals(saved.copy(name = "Cena ligera", items = saved.items.reversed()), diary.meals.first().single())

        diary.deleteMeal(saved.id)
        assertEquals(emptyList<Any>(), diary.meals.first())
    }

    @Test
    fun `water adds up and the last glass can be taken back`() = runTest {
        diary.undoWater(DAY)
        listOf(500, 250).forEach { diary.addWater(WaterEntry(DAY, it, NOW)) }
        diary.addWater(WaterEntry(DAY.minusDays(1), 750, NOW))
        assertEquals(750, diary.waterOn(DAY).first())

        diary.undoWater(DAY)
        assertEquals(500, diary.waterOn(DAY).first())
        assertEquals(750, diary.waterOn(DAY.minusDays(1)).first())
    }

    @Test
    fun `the water adjustment stays within reason`() = runTest {
        diary.saveWaterAdjustment(500)
        assertEquals(500, diary.waterAdjustmentMl.first())

        diary.saveWaterAdjustment(1_000_000)
        assertTrue(diary.waterAdjustmentMl.first() < 10_000)
    }
}
