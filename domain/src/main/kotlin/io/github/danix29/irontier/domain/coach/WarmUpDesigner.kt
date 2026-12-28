package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.MovementPattern
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.routine.RampSet
import io.github.danix29.irontier.domain.routine.WarmUpPlanner

/** From the door to the first hard set. Rules R061-R070. */
object WarmUpDesigner {
    const val RAMP_REST_SECONDS = 45
    private const val BASE_MINUTES = 3
    private const val EXTRA_MINUTES = 2
    private const val EARLY_HOUR = 9
    private const val STIFFER_AGE = 40
    private const val DRILL_SECONDS = 40
    private const val REP_SECONDS = 3

    private data class Step(val percent: Int, val reps: Int)

    private val RAMPS = listOf(
        listOf(Step(60, 8)),
        listOf(Step(50, 8), Step(75, 4)),
        listOf(Step(40, 8), Step(60, 5), Step(80, 3)),
        listOf(Step(40, 8), Step(60, 5), Step(75, 3), Step(87, 1)),
    )

    /** Static stretches, only for the end of the session. */
    private val STRETCHES = listOf(
        MuscleGroup.CHEST to "Pectoral en el marco de una puerta, 30 s por lado",
        MuscleGroup.LATS to "Dorsal colgado de la barra, 30 s",
        MuscleGroup.QUADS to "Cuádriceps de pie, 30 s por lado",
        MuscleGroup.HAMSTRINGS to "Isquiosurales con el talón en alto, 30 s por lado",
        MuscleGroup.GLUTES to "Glúteo tumbado con la pierna cruzada, 30 s por lado",
        MuscleGroup.CALVES to "Gemelo contra la pared, 30 s por lado",
        MuscleGroup.DELTS_ANTERIOR to "Hombro cruzando el brazo por delante, 30 s por lado",
        MuscleGroup.DELTS_LATERAL to "Hombro llevando el brazo por detrás de la espalda, 30 s por lado",
        MuscleGroup.DELTS_POSTERIOR to "Parte de atrás del hombro abrazando el codo, 30 s por lado",
        MuscleGroup.TRAPS to "Cuello inclinando la cabeza hacia un lado, 30 s por lado",
        MuscleGroup.TRICEPS to "Tríceps con el codo tras la cabeza, 30 s por lado",
        MuscleGroup.BICEPS to "Bíceps con la palma en la pared y el brazo atrás, 30 s por lado",
        MuscleGroup.FOREARMS to "Antebrazo con el brazo recto y la mano hacia atrás, 30 s por lado",
        MuscleGroup.CORE to "Abdomen boca abajo, con las manos apoyadas y el pecho arriba, 30 s",
        MuscleGroup.LOWER_BACK to "Lumbar sentado sobre los talones y los brazos al frente, 30 s",
    )

    fun design(items: List<CoachItem>, context: CoachContext): CoachedWarmUp {
        val cardio = BASE_MINUTES + // R061
            (if (context.hour < EARLY_HOUR) EXTRA_MINUTES else 0) + // R067
            (if (context.age >= STIFFER_AGE) EXTRA_MINUTES else 0) // R068
        val muscles = items.flatMapTo(mutableSetOf()) { it.exercise.primaryMuscles }
        val chosen = WarmUpPlanner().drillsFor(muscles, context.drills) // R062
        val drills = (chosen + context.drills.filter { it.id in activation(items) }).distinctBy { it.id }
        val ramps = ramps(items.map { it.exercise to it.loadKg }, context.gym.loads)
        return CoachedWarmUp(
            cardioMinutes = cardio,
            drills = drills,
            ramps = ramps,
            coolDown = coolDown(items.map { it.exercise }),
            // R069
            seconds = cardio * 60 + drills.size * DRILL_SECONDS + ramps.sumOf { it.reps * REP_SECONDS + RAMP_REST_SECONDS },
        )
    }

    /** R070. */
    fun coolDown(exercises: List<Exercise>): List<String> {
        val muscles = exercises.flatMapTo(mutableSetOf()) { it.primaryMuscles }
        return STRETCHES.filter { it.first in muscles }.map { it.second }
    }

    /** R066 and R038. */
    private fun activation(items: List<CoachItem>): Set<String> = buildSet {
        val patterns = items.map { it.traits.pattern }
        if (MovementPattern.VERTICAL_PULL in patterns) add("scapular_pull_up")
        if (MovementPattern.SQUAT in patterns || MovementPattern.HINGE in patterns) add("bird_dog")
        if (JointGuard.needsShoulderPreparation(items)) add("band_pull_apart")
    }

    /** R063, R064 and R065: approach sets of the first loaded compound of each pattern. */
    fun ramps(exercises: List<Pair<Exercise, Double?>>, loads: GymLoads = GymLoads()): List<RampSet> = exercises
        .filter { (exercise, _) -> exercise.mechanic == Mechanic.COMPOUND && exercise.loadType == LoadType.EXTERNAL }
        .distinctBy { (exercise, _) -> ExerciseTraits.of(exercise).pattern }
        .flatMap { (exercise, kg) -> rampFor(exercise, kg, loads) }

    private fun rampFor(exercise: Exercise, workingKg: Double?, loads: GymLoads): List<RampSet> {
        if (workingKg == null) return RAMPS[1].map { RampSet(exercise.id, it.percent, it.reps, weightKg = null) }
        val steps = when {
            workingKg < 40 -> RAMPS[0]
            workingKg < 60 -> RAMPS[1]
            workingKg < 100 -> RAMPS[2]
            else -> RAMPS[3]
        }
        return steps
            .map { RampSet(exercise.id, it.percent, it.reps, LoadMath.roundDown(workingKg * it.percent / 100, exercise, loads)) }
            .filter { it.weightKg!! < workingKg }
            .distinctBy { it.weightKg }
    }
}
