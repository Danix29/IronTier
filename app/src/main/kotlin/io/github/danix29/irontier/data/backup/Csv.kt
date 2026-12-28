package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.WaterEntry

/** RFC 4180 with decimal points and UTC instants, so any tool reads it the same way. */
internal object SetCsv {
    private const val HEADER = "completed_at,session_id,exercise_id,exercise,weight_kg,reps,duration_s,rir,body_weight_kg"

    fun write(output: Appendable, sets: Sequence<PerformedSet>, exerciseNames: Map<String, String>) {
        output.append(HEADER).append("\r\n")
        sets.forEach { set ->
            listOf(
                set.completedAt.toString(),
                set.sessionId.toString(),
                escape(set.exerciseId),
                escape(exerciseNames[set.exerciseId].orEmpty()),
                set.weightKg.toString(),
                set.reps.toString(),
                set.durationSeconds.toString(),
                set.rir.toString(),
                set.bodyWeightKg.toString(),
            ).joinTo(output, ",")
            output.append("\r\n")
        }
    }
}

/** Food and water in one table, one row per record. */
internal object DiaryCsv {
    private const val HEADER = "date,logged_at,meal,food,grams,kcal,protein_g,carbs_g,fat_g,fiber_g,water_ml"

    fun write(output: Appendable, entries: Sequence<FoodEntry>, water: Sequence<WaterEntry>) {
        output.append(HEADER).append("\r\n")
        entries.forEach { entry ->
            val n = entry.nutrients
            val numbers = listOf(entry.grams, n.kcal, n.protein, n.carbs, n.fat, n.fiber).joinToString(",") { rounded(it) }
            output.append("${entry.date},${entry.loggedAt},${entry.slot},${escape(entry.name)},$numbers,\r\n")
        }
        water.forEach { output.append("${it.date},${it.loggedAt},,,,,,,,,${it.milliliters}\r\n") }
    }

    private fun rounded(value: Double): String = (Math.round(value * 10) / 10.0).toString()
}

private val FORMULA_START = setOf('=', '+', '-', '@')

/** Names are free text: the leading quote stops spreadsheets, which skip blanks, from running one as a formula. */
private fun escape(text: String): String {
    val safe = if (text.firstOrNull { !it.isWhitespace() && !it.isISOControl() } in FORMULA_START) "'$text" else text
    return if (safe.any { it in ",\"\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
}
