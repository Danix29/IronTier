package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.backup.BackupCodec
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealItem
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.Tier
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WebStoreTest {
    private val store = WebStore()
    private val now = Instant.parse("2026-12-28T18:00:00Z")
    private val today = LocalDate.of(2026, 12, 28)

    private fun set(session: Long, exercise: String, at: Instant = now) = PerformedSet(session, exercise, at, 78.0, 2, 60.0, 8, 0)

    @Test
    fun `a double tap never opens two sessions`() = runTest {
        val first = store.startSession(now, null, Workout("A", emptyList()))
        assertEquals(first, store.startSession(now.plusSeconds(1), null, Workout("B", emptyList())))
        assertEquals("A", store.activeSession.first()!!.title)
    }

    @Test
    fun `undoing removes only the last set of that exercise`() = runTest {
        val id = store.startSession(now, null, Workout("A", emptyList()))
        store.add(listOf(set(id, "bench_press"), set(id, "bench_press", now.plusSeconds(60)), set(id, "dip")))
        store.deleteLastSet(id, "bench_press")
        assertEquals(listOf("bench_press" to now, "dip" to now), store.data.value.sets.map { it.exerciseId to it.completedAt })
        store.deleteLastSet(id, "back_squat")
        assertEquals(2, store.data.value.sets.size)
    }

    @Test
    fun `discarding a session takes its sets and finishing keeps them`() = runTest {
        val finished = store.startSession(now, null, Workout("A", emptyList()))
        store.add(listOf(set(finished, "dip")))
        store.finishSession(finished, now.minusSeconds(5))
        assertEquals(now, store.finishedSession(finished)!!.session.endedAt, "a clock that went back cannot end it before it started")
        val discarded = store.startSession(now, null, Workout("B", emptyList()))
        store.add(listOf(set(discarded, "dip")))
        store.discardSession(discarded)
        assertEquals(listOf(finished), store.data.value.sets.map { it.sessionId })
        assertEquals(listOf(now), store.finishedStarts.first())
        assertNull(store.activeSession.first())
    }

    @Test
    fun `routines get their own identifier and are replaced when saved again`() = runTest {
        val a = store.save(Routine("B", emptyList()))
        val b = store.save(Routine("A", emptyList()))
        store.save(Routine("C", emptyList(), a))
        assertEquals(listOf(b to "A", a to "C"), store.routines.first().map { it.id to it.name })
    }

    @Test
    fun `a deleted food leaves the meals but not the past`() = runTest {
        val food = Food("custom_1", "Bizcocho", Nutrients(300.0, 6.0, 50.0, 9.0, 0.0), 50.0, "ración", isCustom = true)
        store.saveFood(food)
        store.log(listOf(FoodEntry.of(food, 50.0, today, MealSlot.SNACK, now)))
        store.saveMeal(SavedMeal("Solo", listOf(MealItem(food.id, 50.0))))
        store.saveMeal(SavedMeal("Con pollo", listOf(MealItem(food.id, 50.0), MealItem("chicken_breast", 100.0))))
        assertEquals(listOf(food), store.recentFoods(5))
        store.deleteFood(food.id)
        assertEquals(listOf("Con pollo"), store.meals.first().map { it.name })
        assertEquals(listOf("Bizcocho" to null), store.entriesOn(today).first().map { it.name to it.foodId })
        assertTrue(store.recentFoods(5).isEmpty())
    }

    @Test
    fun `water is added up and undone by day`() = runTest {
        store.addWater(WaterEntry(today.minusDays(1), 500, now))
        store.addWater(WaterEntry(today, 250, now))
        store.addWater(WaterEntry(today, 330, now))
        store.undoWater(today)
        assertEquals(250, store.waterOn(today).first())
        assertEquals(500, store.waterOn(today.minusDays(1)).first())
    }

    @Test
    fun `an edited gym replaces the preloaded one until it is deleted`() = runTest {
        val original = GymCatalog.gyms.first()
        store.saveGym(original.copy(name = "Mi gimnasio"))
        store.saveGym(GymProfile.complete("gym_1", "Casa"))
        store.selectGym("gym_1")
        assertEquals("Casa", store.activeGym.first().name)
        store.deleteGym("gym_1")
        assertEquals("Mi gimnasio", store.activeGym.first().name)
        store.deleteGym(original.id)
        assertEquals(original, store.activeGym.first())
    }

    @Test
    fun `other data starts celebrating again`() = runTest {
        val ranks = BestRanks(mapOf(MuscleGroup.CHEST to Tier.GOLD), Tier.GOLD)
        store.save(ranks)
        assertEquals(ranks, store.ranks.first())
        store.replace(WebStore.EMPTY)
        assertNull(store.ranks.first())
    }

    @Test
    fun `everything survives being written and read again`() = runTest {
        val session = store.startSession(now, null, Workout("A", emptyList()))
        store.add(listOf(set(session, "dip")))
        store.log(listOf(FoodEntry(today, MealSlot.LUNCH, "Arroz", 200.0, Nutrients(260.0, 5.0, 56.0, 1.0, 1.0), now)))
        store.saveWaterAdjustment(500)
        val restored = WebStore(BackupCodec.decode(BackupCodec.encode(store.data.value, now)))
        assertEquals(store.data.value, restored.data.value)
    }
}
