package io.github.danix29.irontier.di

import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.PHOTO
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.repository.BackupRepository
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import java.io.ByteArrayOutputStream
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the production graph, with its real database and preferences files. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class AppGraphTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var profiles: ProfileRepository
    @Inject lateinit var gym: GymRepository
    @Inject lateinit var workouts: WorkoutRepository
    @Inject lateinit var checkIns: CheckInRepository
    @Inject lateinit var routines: RoutineRepository
    @Inject lateinit var backup: BackupRepository
    @Inject lateinit var generateWeeklyPlan: GenerateWeeklyPlan
    @Inject lateinit var observeAnatomyMap: ObserveAnatomyMap

    @Before
    fun inject() = hilt.inject()

    @Test
    fun `a user can go from an empty install to a ranked muscle and a backup`() = runTest {
        assertNull(generateWeeklyPlan())
        profiles.save(PROFILE)
        gym.saveUsualGym(GYM)

        val now = Instant.now()
        val session = workouts.startSession(now, checkIns.add(FIX, PHOTO), WORKOUT)
        workouts.add(List(3) { performedSet(session, at = now) })
        workouts.finishSession(session, now)

        val chest = observeAnatomyMap().first()!!.tiers.muscles.getValue(MuscleGroup.CHEST)
        assertTrue(chest.rank.tier > Tier.UNRANKED)

        val plan = generateWeeklyPlan()!!
        assertEquals(PROFILE.trainingDaysPerWeek, plan.days.size)
        assertTrue(plan.days.all { it.exercises.isNotEmpty() && it.warmUp.drills.isNotEmpty() })

        assertEquals(3, backup.export(ByteArrayOutputStream()).sets)
        assertEquals(emptyList<Any>(), routines.routines.first())
    }
}
