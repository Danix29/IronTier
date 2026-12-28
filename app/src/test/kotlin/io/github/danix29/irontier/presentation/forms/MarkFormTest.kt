package io.github.danix29.irontier.presentation.forms

import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.presentation.marks.MarkForm
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MarkFormTest {
    private fun form(id: String) = MarkForm(ExerciseCatalog.exercises.single { it.id == id })

    @Test
    fun `a barbell needs weight and repetitions`() {
        assertNull(form("bench_press").toMark(NOW))
        assertNull(form("bench_press").copy(amount = "5").toMark(NOW))
        assertNull(form("bench_press").copy(weight = "0", amount = "5").toMark(NOW))
        assertNull(form("bench_press").copy(weight = "100", amount = "0").toMark(NOW))
        assertEquals(
            BaselineMark("bench_press", NOW, weightKg = 102.5, reps = 5),
            form("bench_press").copy(weight = "102,5", amount = "5").toMark(NOW),
        )
    }

    @Test
    fun `only the variants that change the load ask for it`() {
        val strict = form("push_up").copy(amount = "30")
        assertEquals(CalisthenicsVariant.PUSH_UP_FULL, strict.variant)
        assertFalse(strict.asksWeight)
        assertEquals(30, strict.toMark(NOW)?.reps)

        val assisted = form("pull_up").copy(variant = CalisthenicsVariant.PULL_UP_ASSISTED, amount = "8")
        assertTrue(assisted.asksWeight)
        assertNull(assisted.toMark(NOW))
        assertEquals(20.0, assisted.copy(weight = "20").toMark(NOW)?.weightKg)

        // A Bulgarian squat may go without dumbbells.
        val bulgarian = form("split_squat").copy(variant = CalisthenicsVariant.BULGARIAN_SQUAT, amount = "12")
        assertEquals(0.0, bulgarian.toMark(NOW)?.weightKg)
    }

    @Test
    fun `weight typed for another variant does not count`() {
        val typed = form("pull_up").copy(variant = CalisthenicsVariant.PULL_UP_STRICT, weight = "20", amount = "8")
        assertEquals(0.0, typed.toMark(NOW)?.weightKg)
    }

    @Test
    fun `a plank is measured in seconds`() {
        val mark = form("plank").copy(amount = "90").toMark(NOW)
        assertEquals(90, mark?.durationSeconds)
        assertEquals(0, mark?.reps)
    }

    @Test
    fun `a mark survives the round trip`() {
        listOf(
            BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 1),
            BaselineMark("dip", NOW, weightKg = 15.0, reps = 6, variant = CalisthenicsVariant.DIP_WEIGHTED),
            BaselineMark("plank", NOW, durationSeconds = 120),
        ).forEach { mark ->
            assertEquals(mark, MarkForm.of(ExerciseCatalog.exercises.single { it.id == mark.exerciseId }, mark).toMark(NOW))
        }
    }
}
