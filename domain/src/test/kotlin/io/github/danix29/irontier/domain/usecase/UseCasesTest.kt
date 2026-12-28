package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.recovery.RecoveryStatus
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.set
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UseCasesTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)

    private fun anatomyMap(store: InMemoryStore) =
        ObserveAnatomyMap(store, store, store, store, TierCalculator(), RecoveryCalculator(), clock)

    private fun weeklyPlan(store: InMemoryStore) =
        GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock)

    @Test
    fun `the map waits for a profile`() = runTest {
        assertNull(anatomyMap(InMemoryStore(null, EXERCISES.values))().first())
    }

    @Test
    fun `the map reacts to a new workout`() = runTest {
        val store = InMemoryStore(profile(), EXERCISES.values)
        val map = anatomyMap(store)()

        assertEquals(Tier.UNRANKED, map.first()!!.tiers.muscles.getValue(MuscleGroup.CHEST).rank.tier)

        store.add(List(6) { set(BENCH, weightKg = 100.0, reps = 5, at = NOW) })
        val updated = map.first()!!

        assertTrue(updated.tiers.muscles.getValue(MuscleGroup.CHEST).rank.tier > Tier.UNRANKED)
        assertEquals(RecoveryStatus.FATIGUED, updated.recovery.getValue(MuscleGroup.CHEST).status)
    }

    @Test
    fun `the map sees the whole twelve week window`() = runTest {
        val store = InMemoryStore(profile(), EXERCISES.values)
        store.add(listOf(set(BENCH, weightKg = 100.0, reps = 5, at = daysAgo(84))))

        assertTrue(anatomyMap(store)().first()!!.tiers.muscles.getValue(MuscleGroup.CHEST).rank.tier > Tier.UNRANKED)
    }

    @Test
    fun `a mark ranks its muscles before the first workout`() = runTest {
        val store = InMemoryStore(profile(), ExerciseCatalog.exercises)
        store.saveMark(BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 5))

        assertTrue(anatomyMap(store)().first()!!.tiers.muscles.getValue(MuscleGroup.CHEST).rank.tier > Tier.UNRANKED)
    }

    @Test
    fun `the weekly plan needs a profile`() = runTest {
        assertNull(weeklyPlan(InMemoryStore(null, ExerciseCatalog.exercises))())
    }

    @Test
    fun `the weekly plan follows the profile and equipment`() = runTest {
        val store = InMemoryStore(profile(trainingDaysPerWeek = 3), ExerciseCatalog.exercises)
        val plan = weeklyPlan(store)(setOf(Equipment.DUMBBELL))

        assertNotNull(plan)
        assertEquals(3, plan!!.days.size)
        assertTrue(plan.days.flatMap { it.exercises }.all { it.exercise.equipment == Equipment.DUMBBELL })
    }

    @Test
    fun `the week is made once while nothing changes, and again as soon as something does`() = runTest {
        val store = InMemoryStore(profile(), EXERCISES.values)
        val clock = MovingClock(NOW)
        val generate = GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock)
        val first = generate()!!

        clock.now += Duration.ofMinutes(4)
        assertSame(first, generate())

        val changes = listOf<suspend () -> Unit>(
            { store.add(listOf(set(BENCH, weightKg = 100.0, reps = 5, at = NOW))) },
            { store.save(profile(weightKg = 90.0)) },
            { store.saveMark(BaselineMark(BENCH.id, NOW, weightKg = 100.0, reps = 1)) },
            { clock.now += Duration.ofHours(1) },
        )
        changes.forEachIndexed { index, change ->
            val before = generate()
            change()
            assertNotSame(before, generate(), "change $index")
        }
        assertNotSame(generate(), generate(setOf(Equipment.BODYWEIGHT)))
    }

    private class MovingClock(var now: Instant) : Clock() {
        override fun instant() = now
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
    }
}
