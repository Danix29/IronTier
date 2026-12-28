package io.github.danix29.irontier.data.local

import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.model.MuscleGroup
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun `every catalog value survives a round trip`() {
        ExerciseCatalog.exercises.forEach {
            assertEquals(it.stimulus, converters.jsonToStimulus(converters.stimulusToJson(it.stimulus)), it.id)
            assertEquals(it.standard, converters.jsonToStandard(converters.standardToJson(it.standard)), it.id)
        }
    }

    @Test
    fun `missing values stay missing`() {
        assertNull(converters.standardToJson(null))
        assertNull(converters.jsonToStandard(null))
        assertNull(converters.instantToMillis(null))
        assertNull(converters.millisToInstant(null))
    }

    @Test
    fun `instants keep their milliseconds`() {
        val instant = Instant.parse("2026-12-28T12:00:00.123Z")

        assertEquals(instant, converters.millisToInstant(converters.instantToMillis(instant)))
    }

    @Test
    fun `stored muscle names never change`() {
        assertEquals(
            "CHEST LATS TRAPS DELTS_ANTERIOR DELTS_LATERAL DELTS_POSTERIOR BICEPS TRICEPS FOREARMS CORE " +
                "LOWER_BACK QUADS HAMSTRINGS GLUTES CALVES",
            MuscleGroup.entries.joinToString(" "),
        )
    }
}
