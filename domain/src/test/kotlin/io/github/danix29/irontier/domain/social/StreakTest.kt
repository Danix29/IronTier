package io.github.danix29.irontier.domain.social

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

/** 2026-12-28 is a Monday. */
class StreakTest {
    private val monday = LocalDate.parse("2026-12-28")

    private fun streak(vararg daysAgo: Long, target: Int = 2, today: LocalDate = monday.plusDays(3)) =
        Streak.of(daysAgo.map { monday.minusDays(it) }, target, today)

    @Test
    fun `counts consecutive weeks that reach the target`() {
        assertEquals(2, streak(7, 6, 14, 13).weeks)
    }

    @Test
    fun `the week in progress adds up once it reaches the target but never breaks the streak`() {
        assertEquals(Streak(weeks = 1, daysThisWeek = 1, target = 2), streak(0, 7, 6))
        assertEquals(Streak(weeks = 2, daysThisWeek = 2, target = 2), streak(0, -1, 7, 6))
    }

    @Test
    fun `a week below the target ends it`() {
        assertEquals(1, streak(7, 6, 14, 21, 20).weeks)
    }

    @Test
    fun `an empty week ends it`() {
        assertEquals(0, streak(14, 13).weeks)
    }

    @Test
    fun `two sessions on the same day count once`() {
        assertEquals(Streak(weeks = 0, daysThisWeek = 1, target = 2), streak(0, 0))
    }

    @Test
    fun `weeks run from Monday to Sunday, also across the new year`() {
        assertEquals(1, Streak.of(listOf(LocalDate.parse("2027-01-03")), 1, LocalDate.parse("2027-01-04")).weeks)
        assertEquals(2, Streak.of(listOf(monday, LocalDate.parse("2027-01-04")), 1, LocalDate.parse("2027-01-05")).weeks)
    }

    @Test
    fun `without sessions there is no streak`() {
        assertEquals(Streak(weeks = 0, daysThisWeek = 0, target = 2), streak())
    }

    @Test
    fun `future dates from a wrong clock are ignored`() {
        assertEquals(0, streak(-10, -11).daysThisWeek)
    }

    @Test
    fun `the target must be positive`() {
        assertThrows<IllegalArgumentException> { streak(target = 0) }
    }
}
