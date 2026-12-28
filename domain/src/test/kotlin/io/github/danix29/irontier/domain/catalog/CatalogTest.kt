package io.github.danix29.irontier.domain.catalog

import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.tier.StrengthIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class CatalogTest {
    private val exercises = ExerciseCatalog.exercises

    @Test
    fun `identifiers and names are unique`() {
        assertTrue(exercises.isNotEmpty())
        assertEquals(exercises.size, exercises.distinctBy { it.id }.size)
        assertEquals(exercises.size, exercises.distinctBy { it.name }.size)
        assertEquals(MobilityCatalog.drills.size, MobilityCatalog.drills.distinctBy { it.id }.size)
    }

    @ParameterizedTest
    @EnumSource(MuscleGroup::class)
    fun `every muscle can be ranked, varied and warmed up`(muscle: MuscleGroup) {
        val primary = exercises.filter { muscle in it.primaryMuscles }

        assertTrue(primary.size >= 2, "needs variety: $primary")
        assertTrue(primary.any { it.standard != null }, "needs a strength standard")
        assertTrue(MobilityCatalog.drills.any { muscle in it.muscles }, "needs a mobility drill")
    }

    @Test
    fun `every standard matches the unit its exercise is recorded in`() {
        exercises.filter { it.standard != null }.forEach { exercise ->
            val timed = exercise.loadType == LoadType.DURATION
            val set = PerformedSet(
                sessionId = 1,
                exerciseId = exercise.id,
                completedAt = NOW,
                bodyWeightKg = 80.0,
                rir = 0,
                weightKg = 20.0,
                reps = if (timed) 0 else 5,
                durationSeconds = if (timed) 30 else 0,
            )
            assertNotNull(StrengthIndex.of(set, exercise, BiologicalSex.MALE), exercise.id)
        }
    }

    @Test
    fun `body weight only counts as load in unloaded exercises`() {
        exercises.forEach {
            assertEquals(it.loadType == LoadType.BODYWEIGHT, it.bodyweightFraction > 0.0, it.id)
        }
    }

    @Test
    fun `demanding exercises stay in the catalog for manual use`() {
        val levels = exercises.associate { it.id to it.minExperience }

        listOf("pull_up", "chin_up", "dip", "pike_push_up", "hanging_leg_raise", "front_squat", "bulgarian_split_squat")
            .forEach { assertEquals(ExperienceLevel.INTERMEDIATE, levels[it], it) }
        assertEquals(ExperienceLevel.ADVANCED, levels["nordic_curl"])
    }

    @ParameterizedTest
    @EnumSource(MuscleGroup::class)
    fun `beginners have an exercise for every muscle`(muscle: MuscleGroup) {
        assertTrue(exercises.any { muscle in it.primaryMuscles && it.minExperience == ExperienceLevel.BEGINNER })
    }

    @Test
    fun `the main muscles can be trained without equipment`() {
        val reachable = exercises.filter { it.equipment == Equipment.BODYWEIGHT }.flatMap { it.primaryMuscles }.toSet()
        val required = MuscleGroup.entries.toSet() - MuscleGroup.DELTS_LATERAL

        assertEquals(emptySet<MuscleGroup>(), required - reachable)
    }
}
