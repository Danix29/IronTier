package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.performedSet
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SetCsvTest {
    private fun nameColumn(name: String): String {
        val exercise = CUSTOM_EXERCISE.copy(name = name)
        val csv = SetCsv.encode(listOf(performedSet(1, exercise.id)), mapOf(exercise.id to exercise))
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
    }

    @Test
    fun `sets of deleted exercises keep their id`() {
        val row = SetCsv.encode(listOf(performedSet(1, "deleted")), emptyMap()).lines()[1]

        assertEquals("deleted,,42.5", row.split(",", limit = 3)[2].substringBefore(",8,"))
    }
}
