package io.github.danix29.irontier.presentation.nav

import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget

/**
 * A detailed workout as the argument of a destination, so what was on the screen is what gets started, even if Android
 * kills the process while the camera is open.
 */
object PlanCodec {
    private const val FIELDS = 9

    fun encode(exercises: List<RoutineExercise>): String = exercises.joinToString("|") { it.encode() }

    /** Skips what it cannot read. */
    fun decode(text: String): List<RoutineExercise> = text.split('|').mapNotNull { decodeExercise(it.split(';')) }

    private fun RoutineExercise.encode(): String = listOf(
        exerciseId, sets, target.range.first, target.range.last, target.rir, restSeconds, weightKg ?: "", tempo ?: "", superset ?: "",
    ).joinToString(";")

    private fun decodeExercise(fields: List<String>): RoutineExercise? {
        if (fields.size != FIELDS) return null
        return try {
            RoutineExercise(
                exerciseId = fields[0],
                sets = fields[1].toInt(),
                target = SetTarget(fields[2].toInt()..fields[3].toInt(), fields[4].toInt()),
                restSeconds = fields[5].toInt(),
                weightKg = fields[6].toDoubleOrNull(),
                tempo = Tempo.parse(fields[7]),
                superset = fields[8].toIntOrNull(),
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
