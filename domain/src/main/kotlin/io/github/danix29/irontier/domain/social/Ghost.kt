package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.tier.OneRepMax
import java.time.Instant

/** @property oneRepMaxKg only for external loads: in body weight exercises it would reveal the owner's body weight. */
data class GhostSet(
    val weightKg: Double,
    val reps: Int,
    val seconds: Int,
    val rir: Int,
    val oneRepMaxKg: Double?,
)

data class GhostExercise(val exerciseId: String, val name: String, val sets: List<GhostSet>)

enum class GhostLead { AHEAD, LEVEL, BEHIND }

/** The user's set minus the ghost's. */
data class GhostDelta(val weightKg: Double, val reps: Int, val seconds: Int, val lead: GhostLead)

/** A finished session, small enough to download once and race against offline. */
data class GhostWorkout(val title: String, val completedAt: Instant, val exercises: List<GhostExercise>) {
    /** @param index position of the set within the exercise; null when the ghost did not get that far. */
    fun reference(exerciseId: String, index: Int): GhostSet? =
        exercises.firstOrNull { it.exerciseId == exerciseId }?.sets?.getOrNull(index)

    fun race(exerciseId: String, index: Int, mine: PerformedSet): GhostDelta? {
        val ghost = reference(exerciseId, index) ?: return null
        val order = if (ghost.oneRepMaxKg != null && mine.reps > 0) {
            OneRepMax.epley(mine.weightKg, mine.reps, mine.rir).compareTo(ghost.oneRepMaxKg)
        } else {
            compareValuesBy(mine.toGhostSet(null), ghost, GhostSet::weightKg, GhostSet::reps, GhostSet::seconds)
        }
        return GhostDelta(
            weightKg = mine.weightKg - ghost.weightKg,
            reps = mine.reps - ghost.reps,
            seconds = mine.durationSeconds - ghost.seconds,
            lead = when {
                order > 0 -> GhostLead.AHEAD
                order < 0 -> GhostLead.BEHIND
                else -> GhostLead.LEVEL
            },
        )
    }

    companion object {
        fun of(
            title: String,
            completedAt: Instant,
            sets: List<PerformedSet>,
            exercises: Map<String, Exercise>,
        ): GhostWorkout {
            val byExercise = sets.sortedBy { it.completedAt }.groupBy { it.exerciseId }
            return GhostWorkout(
                title,
                completedAt,
                byExercise.mapNotNull { (id, done) ->
                    exercises[id]?.let { exercise -> GhostExercise(id, exercise.name, done.map { it.toGhostSet(exercise) }) }
                },
            )
        }

        private fun PerformedSet.toGhostSet(exercise: Exercise?): GhostSet {
            val isExternalLoad = exercise?.bodyweightFraction == 0.0 && weightKg > 0.0 && reps > 0
            return GhostSet(
                weightKg = weightKg,
                reps = reps,
                seconds = durationSeconds,
                rir = rir,
                oneRepMaxKg = if (isExternalLoad) OneRepMax.epley(weightKg, reps, rir) else null,
            )
        }
    }
}
