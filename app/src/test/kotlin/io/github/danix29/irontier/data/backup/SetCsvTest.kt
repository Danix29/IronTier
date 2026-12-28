package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.performedSet
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SetCsvTest {
    private fun csvOf(exerciseId: String, names: Map<String, String>) =
        buildString { SetCsv.write(this, sequenceOf(performedSet(1, exerciseId)), names) }

    private fun nameColumn(name: String): String {
        val exercise = CUSTOM_EXERCISE.copy(name = name)
        val csv = csvOf(exercise.id, mapOf(exercise.id to exercise.name))
        return csv.substringAfter("custom_1,").substringBefore(",42.5")
    }

    @Test
    fun `separators and quotes are escaped`() {
        assertEquals("\"Curl, \"\"21s\"\"\"", nameColumn("Curl, \"21s\""))
    }

    @Test
    fun `a name cannot become a formula`() {
        assertEquals("'=1+1", nameColumn("=1+1"))
        assertEquals("'@SUM", nameColumn("@SUM"))
        assertEquals("'  =1+1", nameColumn("  =1+1"))
        assertEquals("\"'\n=1+1\"", nameColumn("\n=1+1"))
        assertEquals("' \u00A0-1", nameColumn(" \u00A0-1"))
    }

    @Test
    fun `sets of deleted exercises keep their id`() {
        val row = csvOf("deleted", emptyMap()).lines()[1]

        assertEquals("deleted,,42.5", row.split(",", limit = 3)[2].substringBefore(",8,"))
    }
}
