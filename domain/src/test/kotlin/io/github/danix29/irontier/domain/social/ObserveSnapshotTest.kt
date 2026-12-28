package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ObserveSnapshotTest {
    private val now = Instant.parse("2026-12-28T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val privacy = MutableStateFlow(SocialPrivacy())

    private val profile = UserProfile(
        sex = BiologicalSex.MALE,
        birthDate = LocalDate.of(2000, 1, 1),
        weightKg = 80.0,
        heightCm = 180.0,
        experience = ExperienceLevel.INTERMEDIATE,
        goal = TrainingGoal.STRENGTH,
        activity = ActivityLevel.HIGH,
        trainingDaysPerWeek = 4,
    )

    private fun observe(store: InMemoryStore) =
        ObserveSnapshot(store, store, store, SnapshotFactory(TierCalculator(), ZoneOffset.UTC), clock, ZoneOffset.UTC)(privacy)

    @Test
    fun `without a profile there is nothing to show`() = runTest {
        assertNull(observe(InMemoryStore(null, ExerciseCatalog.exercises)).first())
    }

    @Test
    fun `the body weight appears only while the user allows it`() = runTest {
        val store = InMemoryStore(profile, ExerciseCatalog.exercises)
        store.sets.value = listOf(PerformedSet(1, "bench_press", now, bodyWeightKg = 80.0, rir = 1, weightKg = 80.0, reps = 5))

        val hidden = observe(store).first()!!
        privacy.value = SocialPrivacy(hideBodyWeight = false)
        val shown = observe(store).first()!!

        assertNull(hidden.bodyWeightKg)
        assertEquals(profile.weightKg, shown.bodyWeightKg)
        assertEquals(listOf("bench_press"), shown.records.map { it.exerciseId })
    }

    /** The flow lives as long as the app, which may stay in memory for weeks. */
    @Test
    fun `each new reader asks for the sets of its own day`() = runTest {
        val store = InMemoryStore(profile, ExerciseCatalog.exercises)
        val asked = mutableListOf<Instant>()
        val workouts = object : WorkoutRepository by store {
            override fun setsSince(since: Instant) = store.setsSince(since).also { asked += since }
        }
        var today = now
        val moving = object : Clock() {
            override fun instant() = today
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: ZoneId?) = this
        }
        val snapshot =
            ObserveSnapshot(store, store, workouts, SnapshotFactory(TierCalculator(), ZoneOffset.UTC), moving, ZoneOffset.UTC)(privacy)

        snapshot.first()
        today = now + Duration.ofDays(7)
        snapshot.first()

        assertEquals(listOf(now, today).map { it - TierCalculator.STRENGTH_WINDOW }, asked)
    }
}
