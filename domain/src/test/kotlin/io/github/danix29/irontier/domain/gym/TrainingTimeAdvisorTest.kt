package io.github.danix29.irontier.domain.gym

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.Exercise
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class TrainingTimeAdvisorTest {
    private val gym = GymCatalog.BASIC_FIT_HILADOS
    private val advisor = TrainingTimeAdvisor()
    private val catalog = ExerciseCatalog.exercises.associateBy { it.id }

    private fun routine(vararg ids: String) = ids.map { catalog.getValue(it) to 3 }
    private fun crowd(vararg reports: OccupancyReport) = CrowdModel(gym, reports.toList(), NOW)
    private fun advise(ids: List<Pair<Exercise, Int>>, day: DayOfWeek, hour: Int, minutes: Int = 60) =
        advisor.advise(ids, gym, crowd(), day, hour, minutes)

    private val benchAndCables = routine("bench_press", "cable_fly", "triceps_pushdown")
    private val coreAndDumbbells = routine("plank", "lateral_raise", "dumbbell_curl")

    @Test
    fun `the same hour is bad for bench and cables and good for abdominals and dumbbells`() {
        val bad = advise(benchAndCables, MONDAY, 19)
        assertEquals(TimeVerdict.SATURATED, bad.now!!.verdict)
        assertEquals(Station.BENCH, bad.bottleneck)
        assertEquals(TimeVerdict.OPTIMAL, advise(coreAndDumbbells, MONDAY, 19).now!!.verdict)
    }

    @Test
    fun `tuesday at eleven is a good moment even for bench and cables`() {
        assertEquals(TimeVerdict.OPTIMAL, advise(benchAndCables, TUESDAY, 11).now!!.verdict)
    }

    @Test
    fun `the best hours are still to come and leave time to finish before closing`() {
        val advice = advise(benchAndCables, SUNDAY, 17, minutes = 80)
        assertTrue(advice.best.isNotEmpty())
        assertTrue(advice.best.all { it.hour >= 17 && it.hour + 2 <= 21 })
        val waits = advise(benchAndCables, MONDAY, 6).best.map { it.wait }
        assertEquals(3, waits.size)
        assertTrue(waits.all { it < 0.3 })
    }

    @Test
    fun `what others see moves the curve and what the user sees still counts`() {
        val expected = crowd().occupancy(MONDAY, 19)!!
        val calm = SharedOccupancy(gym.id, MONDAY, 19, percent = 15, reports = 200)
        val shared = CrowdModel(gym, emptyList(), NOW, listOf(calm)).occupancy(MONDAY, 19)!!
        assertTrue(shared < expected - 20)
        assertEquals(expected, CrowdModel(gym, emptyList(), NOW, listOf(calm.copy(gymId = "other"))).occupancy(MONDAY, 19))

        val full = List(6) { OccupancyReport(gym.id, MONDAY, 19, OccupancyLevel.FULL, NOW) }
        assertTrue(CrowdModel(gym, full, NOW, listOf(calm)).occupancy(MONDAY, 19)!! > shared + 15)
    }

    @Test
    fun `one saturated station is enough to rule out an optimal hour`() {
        val legs = listOf(catalog.getValue("back_squat") to 3, catalog.getValue("machine_calf_raise") to 4, catalog.getValue("plank") to 4, catalog.getValue("hanging_leg_raise") to 4)
        val now = advise(legs, MONDAY, 19).now!!
        assertTrue(now.wait < 0.5, "the average hides the rack: ${now.wait}")
        assertEquals(TimeVerdict.MODERATE, now.verdict)
    }

    @Test
    fun `before opening there is no verdict for now but there are suggestions`() {
        val advice = advise(benchAndCables, MONDAY, 4)
        assertNull(advice.now)
        assertEquals(6, advice.hours.first().hour)
    }

    @Test
    fun `a closed day or an unknown crowd gives no hours`() {
        val closed = gym.copy(hours = gym.hours - MONDAY)
        assertTrue(advisor.advise(benchAndCables, closed, crowd(), MONDAY, 10, 60).hours.isEmpty())
        val unknown = GymProfile.complete("home", "Casa").copy(hours = gym.hours)
        assertTrue(advisor.advise(benchAndCables, unknown, CrowdModel(unknown, emptyList(), NOW), MONDAY, 10, 60).hours.isEmpty())
    }

    @Test
    fun `what the user sees corrects the curve, more the newer and closer it is`() {
        fun report(hour: Int, daysAgo: Int = 0) = OccupancyReport(gym.id, MONDAY, hour, OccupancyLevel.EMPTY, daysAgo(daysAgo))
        val official = crowd().occupancy(MONDAY, 19)!!
        val fresh = crowd(report(19)).occupancy(MONDAY, 19)!!
        val old = crowd(report(19, daysAgo = 180)).occupancy(MONDAY, 19)!!
        val neighbour = crowd(report(18)).occupancy(MONDAY, 19)!!
        assertTrue(fresh < neighbour && neighbour < official)
        assertTrue(fresh < old && old < official)
        assertEquals(official, crowd(report(16)).occupancy(MONDAY, 19))
        assertEquals(official, crowd(report(19).copy(gymId = "other")).occupancy(MONDAY, 19))
        assertEquals(official, crowd(report(19).copy(dayOfWeek = TUESDAY)).occupancy(MONDAY, 19))
    }

    @Test
    fun `nothing is known about hours that do not exist or are closed`() {
        for (hour in listOf(-1, 24, 99)) assertNull(crowd().occupancy(MONDAY, hour))
        for (hour in listOf(5, 21, 23)) assertNull(crowd().occupancy(SUNDAY, hour), "$hour")
        assertTrue(crowd().occupancy(SUNDAY, 20) != null)
        assertNull(CrowdModel(gym.copy(hours = gym.hours - MONDAY), emptyList(), NOW).occupancy(MONDAY, 19))
        for (day in DayOfWeek.entries) for (hour in 0..23) {
            if (hour !in gym.hours.getValue(day)) assertEquals(0, gym.crowd.getValue(day)[hour], "$day $hour")
        }
    }

    @Test
    fun `the wait stays between nothing and always, whatever the occupancy`() {
        assertEquals(0.0, TrainingTimeAdvisor.wait(gym, Station.BENCH, -20))
        assertEquals(TrainingTimeAdvisor.wait(gym, Station.BENCH, 100), TrainingTimeAdvisor.wait(gym, Station.BENCH, 300))
    }

    @Test
    fun `reports alone are enough in a gym without a curve`() {
        val home = GymProfile.complete("mine", "Mi gimnasio")
        val model = CrowdModel(home, listOf(OccupancyReport("mine", MONDAY, 10, OccupancyLevel.FULL, NOW)), NOW)
        assertEquals(95, model.occupancy(MONDAY, 10))
        assertNull(model.occupancy(MONDAY, 15))
    }

    @Test
    fun `more units mean less contention and a missing station the most`() {
        assertTrue(gym.copy(stations = gym.stations + (Station.BENCH to 6)).contentionOf(Station.BENCH) < gym.contentionOf(Station.BENCH))
        assertEquals(1.0, gym.copy(stations = gym.stations - Station.MATS).contentionOf(Station.MATS))
    }

    @Test
    fun `the preloaded gym follows its official data`() {
        assertEquals(OpeningHours(6, 24), gym.hours[MONDAY])
        assertEquals(OpeningHours(6, 21), gym.hours[SUNDAY])
        assertEquals(100, gym.crowd.getValue(MONDAY)[19])
        assertEquals(0, gym.crowd.getValue(MONDAY)[3])
        assertTrue(Station.entries.all(gym::has), "machines added by the user count too")
        assertTrue(19 in gym.hours.getValue(MONDAY) && 21 !in gym.hours.getValue(SUNDAY))
    }

    @Test
    fun `an empty routine never waits`() {
        assertEquals(0.0, advise(emptyList(), MONDAY, 19).now!!.wait)
    }

    @Test
    fun `invalid gyms are rejected`() {
        assertThrows<IllegalArgumentException> { OpeningHours(10, 9) }
        assertThrows<IllegalArgumentException> { GymLoads(platesKg = emptyList()) }
        assertThrows<IllegalArgumentException> { GymLoads(dumbbellMaxKg = 0.0) }
        assertThrows<IllegalArgumentException> { gym.copy(crowd = mapOf(MONDAY to listOf(1, 2))) }
        assertThrows<IllegalArgumentException> { gym.copy(stations = mapOf(Station.RACK to 0)) }
        assertThrows<IllegalArgumentException> { OccupancyReport("x", MONDAY, 24, OccupancyLevel.FULL, NOW) }
    }
}
