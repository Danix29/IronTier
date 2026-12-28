package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType

/** The load as it is prepared in the gym. In Spanish, like the rest of the coach's texts. */
object LoadText {
    /** "82,5 kg", "2 × 22 kg", "+10 kg", "Ayuda de 20 kg", "Sin ayuda" or an empty text when there is no external load. */
    fun of(exercise: Exercise, loadKg: Double?, bodyWeightKg: Double): String {
        val assistance = CalisthenicsLadder.assistanceKg(exercise, loadKg, bodyWeightKg)
        return when {
            assistance == 0.0 -> "Sin ayuda"
            assistance != null -> "Ayuda de ${formatKg(assistance)} kg"
            exercise.loadType == LoadType.EXTERNAL && loadKg == null -> "Por calibrar"
            loadKg == null || loadKg == 0.0 -> ""
            exercise.loadType != LoadType.EXTERNAL -> "+${formatKg(loadKg)} kg"
            LoadMath.dumbbells(exercise) == 2 -> "2 × ${formatKg(loadKg / 2)} kg"
            else -> "${formatKg(loadKg)} kg"
        }
    }

    /** How to prepare a load that is not read directly: plates, two dumbbells or assistance. Null when there is nothing to add. */
    fun howToLoad(exercise: Exercise, loadKg: Double, bodyWeightKg: Double, loads: GymLoads): String? = plates(exercise, loadKg, loads)
        ?: of(exercise, loadKg, bodyWeightKg).takeIf {
            LoadMath.dumbbells(exercise) == 2 || CalisthenicsLadder.assistanceKg(exercise, loadKg, bodyWeightKg) != null
        }

    /** "20 + 1,25 por lado", "Solo la barra", or null when the exercise has no plates to put on. */
    fun plates(exercise: Exercise, loadKg: Double?, loads: GymLoads): String? {
        val plates = loadKg?.let { LoadMath.platesPerSide(it, exercise, loads) } ?: return null
        return if (plates.isEmpty()) "Solo la barra" else plates.joinToString(" + ", postfix = " por lado") { formatKg(it) }
    }
}
