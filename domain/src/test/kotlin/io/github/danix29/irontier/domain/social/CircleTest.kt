package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.MuscleGroup
import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CircleTest {
    private val monday = LocalDate.of(2026, 12, 28)
    private val account = SocialAccount("me", "Dani", FriendCode("IRON-7K9P"))

    private fun snapshot(week: LocalDate = monday, chest: Double = 0.4, calves: Double = 0.4, sets: Double = 6.0) = SocialSnapshot(
        globalScore = 0.4,
        muscleScores = mapOf(MuscleGroup.CHEST to chest, MuscleGroup.CALVES to calves),
        weeklySets = mapOf(MuscleGroup.CALVES to sets),
        weekStart = week,
        streak = Streak(weeks = 3, daysThisWeek = 1, target = 4),
        records = listOf(StrengthRecord("bench_press", chest, Instant.EPOCH)),
        bodyWeightKg = null,
    )

    private fun friend(id: String, snapshot: SocialSnapshot?) =
        Friend(id, "Amiga $id", FriendCode("IRON-ABCD"), snapshot, updatedAt = null)

    @Test
    fun `crowns include the user and skip friends without data`() {
        val circle = Circle(listOf(friend("a", snapshot(chest = 0.9)), friend("b", null)))

        val crown = circle.crowns(account, snapshot(chest = 0.5)).single()

        assertEquals(listOf("a", "me"), crown.ranking.map { it.id })
    }

    @Test
    fun `the weak point needs company`() {
        assertNull(Circle().weakPoint(snapshot(calves = 0.1)))
        assertNull(Circle(listOf(friend("a", null))).weakPoint(snapshot(calves = 0.1)))
        assertEquals(
            MuscleGroup.CALVES,
            Circle(listOf(friend("a", snapshot(calves = 0.2)))).weakPoint(snapshot(calves = 0.1))?.muscle,
        )
    }

    @Test
    fun `progress of the challenge is best first and forgets past weeks`() {
        val challenge = WeeklyChallenge(monday, WeakPoint(MuscleGroup.CALVES, 12))
        val circle = Circle(
            listOf(friend("a", snapshot(sets = 9.0)), friend("b", snapshot(week = monday.minusWeeks(1), sets = 20.0)), friend("c", null)),
        )

        val progress = challenge.progress(account, snapshot(sets = 7.5), circle)

        assertEquals(listOf("a" to 9.0, "me" to 7.5, "b" to 0.0), progress.map { it.id to it.sets })
    }

    @Test
    fun `a challenge only lasts its week`() {
        val challenge = WeeklyChallenge(monday, WeakPoint(MuscleGroup.CALVES, 12))

        assertEquals(true, challenge.isCurrent(monday.plusDays(6)))
        assertEquals(false, challenge.isCurrent(monday.plusDays(7)))
    }
}
