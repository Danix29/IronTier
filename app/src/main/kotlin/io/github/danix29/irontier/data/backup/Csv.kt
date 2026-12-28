package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.WaterEntry

/** RFC 4180 with decimal points and UTC instants, so any tool reads it the same way. */
internal object SetCsv {
    private const val HEADER = "completed_at,session_id,exercise_id,exercise,weight_kg,reps,duration_s,rir,body_weight_kg"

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
}

/** Food and water in one table, one row per record. */
internal object DiaryCsv {
    private const val HEADER = "date,logged_at,meal,food,grams,kcal,protein_g,carbs_g,fat_g,fiber_g,water_ml"

    fun encode(entries: List<FoodEntry>, water: List<WaterEntry>): String = buildString {
        append(HEADER).append("\r\n")
        entries.forEach { entry ->
            val n = entry.nutrients
            val numbers = listOf(entry.grams, n.kcal, n.protein, n.carbs, n.fat, n.fiber).joinToString(",") { rounded(it) }
            append("${entry.date},${entry.loggedAt},${entry.slot},${escape(entry.name)},$numbers,\r\n")
        }
        water.forEach { append("${it.date},${it.loggedAt},,,,,,,,,${it.milliliters}\r\n") }
    }

    private fun rounded(value: Double): String = (Math.round(value * 10) / 10.0).toString()
}

private val FORMULA_START = setOf('=', '+', '-', '@', '\t', '\r')

/** Names are free text: the leading quote stops spreadsheets from running one as a formula. */
private fun escape(text: String): String {
    val safe = if (text.firstOrNull() in FORMULA_START) "'$text" else text
    return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
}
