package io.github.danix29.irontier.presentation.workout

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.coach.TodayState
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.LoadCoachContext
import io.github.danix29.irontier.domain.usecase.PrepareWorkout
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-w384dp-h823dp-xxhdpi")
class WorkoutContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)

    @Test
    fun `a routine may have the same exercise twice`() {
        val press = RoutineExercise("bench_press", 4, SetTarget(6..8, 2), 180)
        val state = runBlocking {
            val id = store.save(Routine("Pecho", listOf(press, press.copy(sets = 2))))
            val contexts = LoadCoachContext(store, store, store, store, store, store, store, store, RecoveryCalculator(), clock, clock.zone)
            val plan = GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock)
            val prepared = PrepareWorkout(contexts, plan, store, store)(WorkoutSource.Saved(id))!!
            WorkoutState(WorkoutSource.Saved(id), prepared, TodayState(), prepared.timing, swapped = emptySet())
        }
        compose.setContent { LazyColumn(Modifier.testTag("list")) { workoutDetail(state, WorkoutActions()) } }

        compose.onNodeWithTag("list").performScrollToNode(hasText("Al terminar"))
        compose.onNodeWithText("Al terminar").assertExists()
        compose.onNodeWithText("Sesión corta").assertDoesNotExist()
    }
}
