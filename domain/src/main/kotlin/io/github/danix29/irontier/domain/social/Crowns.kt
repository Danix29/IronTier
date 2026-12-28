package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.tier.StrengthIndex
import java.time.Instant

/** Main lifts with a crown. All are loaded compounds, so relative strength is comparable between people. */
val CROWN_EXERCISES: List<String> =
    listOf("bench_press", "back_squat", "deadlift", "overhead_press", "barbell_row", "pull_up")

/** @property score relative strength from [StrengthIndex], never kilos. */
data class StrengthRecord(val exerciseId: String, val score: Double, val achievedAt: Instant) {
    companion object {
        /** Best mark in each crown exercise. A repeated mark keeps its first date. */
        fun best(sets: List<PerformedSet>, exercises: Map<String, Exercise>, sex: BiologicalSex): List<StrengthRecord> {
            val byExercise = sets.groupBy { it.exerciseId }
            return CROWN_EXERCISES.mapNotNull { id ->
                val exercise = exercises[id] ?: return@mapNotNull null
                byExercise[id].orEmpty()
                    .mapNotNull { set -> StrengthIndex.of(set, exercise, sex)?.let { StrengthRecord(id, it, set.completedAt) } }
                    .minWithOrNull(BEST_FIRST)
            }
        }
    }
}

data class Contender(val id: String, val name: String, val records: List<StrengthRecord>)

data class CrownEntry(val id: String, val name: String, val record: StrengthRecord)

/** @property ranking best first and never empty. */
data class Crown(val exerciseId: String, val ranking: List<CrownEntry>) {
    val leader: CrownEntry get() = ranking.first()
}

/** One crown per exercise with at least one mark. */
fun crownsOf(contenders: List<Contender>): List<Crown> {
    val entries = contenders.flatMap { person -> person.records.map { CrownEntry(person.id, person.name, it) } }
        .groupBy { it.record.exerciseId }
    return CROWN_EXERCISES.mapNotNull { id ->
        entries[id]?.let { marks -> Crown(id, marks.sortedWith(compareBy(BEST_FIRST) { it.record })) }
    }
}

/** The first to reach a mark goes ahead of those who equal it later. */
private val BEST_FIRST: Comparator<StrengthRecord> =
    compareByDescending<StrengthRecord> { it.score }.thenBy { it.achievedAt }
