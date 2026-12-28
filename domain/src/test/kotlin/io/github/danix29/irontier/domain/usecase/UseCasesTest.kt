package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.recovery.RecoveryStatus
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.set
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private class InMemoryStore(
    profile: UserProfile?,
    exercises: Collection<Exercise>,
) : ProfileRepository, ExerciseRepository, WorkoutRepository, MobilityRepository {
    private val sets = MutableStateFlow(emptyList<PerformedSet>())
    override val profile = MutableStateFlow(profile)
    override val exercises = MutableStateFlow(exercises.toList())
    override val drills = MutableStateFlow(MobilityCatalog.drills)
    override val activeSession = MutableStateFlow<WorkoutSession?>(null)

    override suspend fun startSession(startedAt: Instant, checkInId: Long?): Long = error("not used")

    override suspend fun finishSession(id: Long, endedAt: Instant): Unit = error("not used")

    override suspend fun save(profile: UserProfile) {
        this.profile.value = profile
    }

    override suspend fun save(exercise: Exercise) {
        exercises.value += exercise
    }

    override suspend fun delete(id: String) {
        exercises.value = exercises.value.filter { it.id != id }
    }

    override fun setsSince(since: Instant): Flow<List<PerformedSet>> =
        sets.map { all -> all.filter { it.completedAt >= since } }

    override suspend fun add(sets: List<PerformedSet>) {
        this.sets.value += sets
    }
}

class UseCasesTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)

    private fun anatomyMap(store: InMemoryStore) =
        ObserveAnatomyMap(store, store, store, TierCalculator(), RecoveryCalculator(), clock)

    private fun weeklyPlan(store: InMemoryStore) =
        GenerateWeeklyPlan(store, store, store, store, TierCalculator(), RoutineGenerator(), clock)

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
}
