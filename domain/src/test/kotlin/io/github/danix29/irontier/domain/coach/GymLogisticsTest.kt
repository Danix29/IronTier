package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.routine.SetTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GymLogisticsTest {
    private val gym = GymCatalog.BASIC_FIT_HILADOS
    private val day = listOf(
        item("bench_press", 4), item("barbell_row", 4), item("overhead_press", 3),
        item("cable_fly", 3), item("dumbbell_curl", 3), item("triceps_pushdown", 3),
    ).map { it.copy(restSeconds = 120, tempo = Tempo(3, 1, 1, 0)) }
    private fun fit(minutes: Int, context: CoachContext = context()) = GymLogistics.fit(day, minutes, 480, context)
    private fun List<CoachItem>.isolations() = count { it.exercise.mechanic == Mechanic.ISOLATION }

    @Test
    fun `R041 a short session drops accessories before compounds`() {
        val short = fit(45)
        assertTrue(GymLogistics.time(short, 480, context()).totalSeconds <= 45 * 60)
        assertTrue(short.isolations() < day.isolations())
        assertEquals(3, short.size - short.isolations())
    }

    @Test
    fun `R042 compounds always keep two sets`() {
        val tiny = fit(20)
        assertTrue(tiny.isNotEmpty())
        assertTrue(tiny.all { it.sets >= 2 && it.exercise.mechanic == Mechanic.COMPOUND })
    }

    @Test
    fun `R043 opposed accessories become a superset`() {
        val pair = fit(57).filter { it.superset != null }
        assertEquals(2, pair.size)
        assertEquals(pair[0].superset, pair[1].superset)
        assertTrue(pair[0].exercise.primaryMuscles.intersect(pair[1].exercise.primaryMuscles).isEmpty())
        assertTrue(pair[0].restSeconds < pair[1].restSeconds)
    }

    @Test
    fun `R044 with queues there is no superset across two stations`() {
        val peak = context(today = TodayState(isPeakMode = true))
        assertFalse(GymLogistics.canPair(item("cable_fly"), item("dumbbell_curl"), peak))
        assertTrue(GymLogistics.canPair(item("cable_fly"), item("cable_curl"), peak))
        assertTrue(GymLogistics.canPair(item("cable_fly"), item("dumbbell_curl"), context()))
    }

    @Test
    fun `R045 exercises of the same zone go together when they demand the same`() {
        val order = BalanceEngine.order(items("cable_curl", "lateral_raise", "triceps_pushdown", "reverse_fly"), context())
        val zones = order.map { it.traits.station.zone }
        assertEquals(1, zones.zipWithNext().count { (a, b) -> a != b }, order.ids().toString())
    }

    @Test
    fun `R046 at rush hour the day starts where there is no queue`() {
        val peak = context(occupancy = 100, today = TodayState(isPeakMode = true))
        assertEquals("dumbbell_shoulder_press", BalanceEngine.order(items("bench_press", "dumbbell_shoulder_press"), peak).ids().first())
        assertEquals("bench_press", BalanceEngine.order(items("bench_press", "dumbbell_shoulder_press"), context()).ids().first())
    }

    @Test
    fun `R047 rush hour mode swaps saturated stations for calmer equivalents`() {
        val peak = context(occupancy = 100, today = TodayState(isPeakMode = true))
        val changed = GymLogistics.avoidQueues(items("bench_press", "plank"), peak)
        assertNotEquals("bench_press", changed[0].exercise.id)
        assertEquals(item("bench_press").traits.pattern, changed[0].traits.pattern)
        assertTrue(gym.contentionOf(changed[0].traits.station) < gym.contentionOf(Station.BENCH))
        assertEquals("plank", changed[1].exercise.id)
    }

    @Test
    fun `R048 what the gym lacks is replaced before showing the routine`() {
        val noBench = gym.copy(stations = gym.stations - Station.BENCH)
        val replaced = GymLogistics.replaceMissing(items("bench_press"), context(gym = noBench)).single()
        assertTrue(noBench.has(replaced.traits.station))
        assertEquals("bench_press", replaced.replaces?.id)
        val bare = gym.copy(stations = mapOf(Station.CALF_MACHINE to 1))
        assertTrue(GymLogistics.replaceMissing(items("bench_press"), context(gym = bare)).isEmpty())
    }

    @Test
    fun `R049 loading a bar takes longer than picking up dumbbells`() {
        fun seconds(id: String) = GymLogistics.time(listOf(item(id).copy(restSeconds = 60)), 0, context()).setupSeconds
        assertEquals(90, seconds("bench_press"))
        assertEquals(30, seconds("dumbbell_bench_press"))
    }

    @Test
    fun `R050 the duration adds warm-up, work and rest`() {
        val plan = listOf(item("bench_press", 3, SetTarget(8..8, 2)).copy(restSeconds = 120, tempo = Tempo(3, 1, 1, 0)))
        val time = GymLogistics.time(plan, 300, context())
        assertEquals(300, time.warmUpSeconds)
        assertEquals(3 * 8 * 5, time.workSeconds)
        assertEquals(2 * 120, time.restSeconds)
        assertEquals(300 + 120 + 240 + 90, time.totalSeconds)
    }

    @Test
    fun `R043 a superset has the same sets on both sides and its changes take time`() {
        assertFalse(GymLogistics.canPair(item("cable_fly", 3), item("dumbbell_curl", 2), context()))
        val pair = fit(57).filter { it.superset != null }
        assertEquals(pair[0].sets, pair[1].sets)
        val rest = GymLogistics.time(pair, 0, context()).restSeconds
        assertEquals(pair[0].sets * 15 + (pair[1].sets - 1) * pair[1].restSeconds, rest)
    }

    @Test
    fun `R044 a gym that is really full counts without the switch`() {
        assertFalse(GymLogistics.canPair(item("cable_fly"), item("dumbbell_curl"), context(occupancy = 95)))
        assertTrue(GymLogistics.canPair(item("cable_fly"), item("dumbbell_curl"), context(occupancy = 20)))
    }

    @Test
    fun `R046 the switch orders the day even if the forecast was calm`() {
        val peak = context(occupancy = 10, today = TodayState(isPeakMode = true))
        assertEquals("dumbbell_shoulder_press", BalanceEngine.order(items("bench_press", "dumbbell_shoulder_press"), peak).ids().first())
    }

    @Test
    fun `R047 avoiding a queue never brings back what hurts`() {
        for (joint in Joint.entries) {
            val peak = context(occupancy = 100, today = TodayState(isPeakMode = true), settings = CoachSettings(setOf(joint)), age = 60)
            val changed = GymLogistics.avoidQueues(CATALOG.keys.map { item(it) }.take(20), peak)
            changed.filter { it.replaces != null }.forEach { item ->
                assertFalse(joint in item.traits.stressed, "$joint ${item.replaces?.id} -> ${item.exercise.id}")
                assertTrue(!item.traits.isAxial || ExerciseTraits.of(item.replaces!!).isAxial)
            }
        }
    }
}
