package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet

/** RFC 4180 with decimal points and UTC instants, so any tool reads it the same way. */
internal object SetCsv {
    private const val HEADER = "completed_at,session_id,exercise_id,exercise,weight_kg,reps,duration_s,rir,body_weight_kg"
    private val FORMULA_START = setOf('=', '+', '-', '@', '\t', '\r')

    fun encode(sets: List<PerformedSet>, exercises: Map<String, Exercise>): String = buildString {
        append(HEADER).append("\r\n")
        sets.forEach { set ->
            listOf(
                set.completedAt.toString(),
                set.sessionId.toString(),
                escape(set.exerciseId),
                escape(exercises[set.exerciseId]?.name.orEmpty()),
                set.weightKg.toString(),
                set.reps.toString(),
                set.durationSeconds.toString(),
                set.rir.toString(),
                set.bodyWeightKg.toString(),
            ).joinTo(this, ",")
            append("\r\n")
        }
    }

    /** Names are free text: the leading quote stops spreadsheets from running one as a formula. */
    private fun escape(text: String): String {
        val safe = if (text.firstOrNull() in FORMULA_START) "'$text" else text
        return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
    }
}
