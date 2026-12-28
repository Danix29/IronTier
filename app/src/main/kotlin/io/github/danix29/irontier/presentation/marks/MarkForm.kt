package io.github.danix29.irontier.presentation.marks

import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.body.VariantLoad
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.toDecimalOrNull
import java.time.Instant

/** The best set of an exercise as it is being typed. */
data class MarkForm(
    val exercise: Exercise,
    val variant: CalisthenicsVariant? = CalisthenicsVariant.of(exercise.id).firstOrNull(),
    val weight: String = "",
    val amount: String = "",
) {
    val isTimed: Boolean get() = exercise.loadType == LoadType.DURATION

    /** Weighted exercises always need it; the others, only the variants that change the load. */
    val asksWeight: Boolean
        get() = if (variant == null) exercise.loadType == LoadType.EXTERNAL else variant.load != VariantLoad.NONE

    /** A weighted variant may also be done without extra weight; a barbell may not. */
    private val weightKg: Double?
        get() = when {
            !asksWeight -> 0.0
            weight.isBlank() && variant?.load == VariantLoad.ADDED -> 0.0
            else -> weight.toDecimalOrNull()?.takeIf { it > 0 && it <= PerformedSet.MAX_WEIGHT_KG }
        }

    /** Null while something is missing or makes no sense. */
    fun toMark(at: Instant): BaselineMark? {
        val count = amount.toIntOrNull()?.takeIf { it in 1..(if (isTimed) MAX_SECONDS else MAX_REPS) } ?: return null
        return BaselineMark(
            exerciseId = exercise.id,
            recordedAt = at,
            weightKg = weightKg ?: return null,
            reps = if (isTimed) 0 else count,
            durationSeconds = if (isTimed) count else 0,
            variant = variant,
        )
    }

    companion object {
        const val MAX_REPS = 200
        const val MAX_SECONDS = 3600

        fun of(exercise: Exercise, mark: BaselineMark?): MarkForm = if (mark == null) {
            MarkForm(exercise)
        } else {
            MarkForm(
                exercise = exercise,
                variant = mark.variant ?: CalisthenicsVariant.of(exercise.id).firstOrNull(),
                weight = if (mark.weightKg > 0) formatDecimal(mark.weightKg) else "",
                amount = (if (mark.reps > 0) mark.reps else mark.durationSeconds).toString(),
            )
        }
    }
}
