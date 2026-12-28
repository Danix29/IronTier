package io.github.danix29.irontier.domain.catalog

import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.model.Exercise
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TechniqueCatalogTest {
    private fun Technique.texts() = listOf(setup, internalCue, externalCue, safety) + execution + mistakes

    @Test
    fun `every exercise of the catalog has its own complete guide`() {
        for (exercise in ExerciseCatalog.exercises) {
            val guide = TechniqueCatalog.of(exercise)
            assertTrue(guide.isSpecific, exercise.id)
            assertTrue(guide.execution.size >= 2 && guide.mistakes.size >= 2, exercise.id)
            assertTrue(guide.texts().all { it.isNotBlank() && it.first().isUpperCase() }, "${exercise.id}: ${guide.texts()}")
        }
        assertEquals(ExerciseCatalog.exercises.map { it.id }.toSet(), TechniqueCatalog.ids)
    }

    @Test
    fun `an exercise created by the user gets the guide of its movement`() {
        val guide = TechniqueCatalog.of(CUSTOM_CURL)
        assertTrue(!guide.isSpecific && guide.texts().all { it.isNotBlank() })
        for (exercise: Exercise in ExerciseCatalog.exercises) {
            val custom = exercise.copy(id = "custom-${exercise.id}", isCustom = true)
            assertTrue(TechniqueCatalog.of(custom).execution.isNotEmpty(), exercise.id)
        }
    }
}
