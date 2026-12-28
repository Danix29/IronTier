package io.github.danix29.irontier.presentation.marks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.body.BaselineEvaluator
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property oneRepMaxKg estimated from the mark, body weight included. Only for exercises that load a bar or a machine. */
data class MarkRow(val exercise: Exercise, val mark: BaselineMark?, val oneRepMaxKg: Double?)

@HiltViewModel
class MarksViewModel @Inject constructor(
    private val baselines: BaselineRepository,
    exercises: ExerciseRepository,
    profiles: ProfileRepository,
    private val clock: Clock,
) : ViewModel() {
    val rows: StateFlow<List<MarkRow>?> = combine(
        baselines.marks,
        exercises.exercises,
        profiles.profile,
    ) { marks, exercises, profile ->
        val catalog = exercises.associateBy { it.id }
        val byExercise = marks.associateBy { it.exerciseId }
        (KEY_EXERCISES + byExercise.keys).distinct().mapNotNull { id ->
            val exercise = catalog[id] ?: return@mapNotNull null
            val mark = byExercise[id]
            val max = if (mark == null || profile == null || exercise.loadType != LoadType.EXTERNAL) null else mark.max(exercise, profile.weightKg)
            MarkRow(exercise, mark, max)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun BaselineMark.max(exercise: Exercise, bodyWeightKg: Double) = BaselineEvaluator.oneRepMaxKg(this, exercise, bodyWeightKg)

    fun now(): Instant = clock.instant()

    fun save(mark: BaselineMark) {
        viewModelScope.launch { baselines.saveMark(mark) }
    }

    fun delete(exerciseId: String) {
        viewModelScope.launch { baselines.deleteMark(exerciseId) }
    }

    companion object {
        val KEY_EXERCISES = listOf(
            "back_squat", "bench_press", "deadlift", "overhead_press", "barbell_row",
            "push_up", "pull_up", "dip", "split_squat", "plank",
        )
    }
}
