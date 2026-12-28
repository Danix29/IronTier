package io.github.danix29.irontier.presentation.forms

import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.presentation.nav.PlanCodec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlanCodecTest {
    private val full = RoutineExercise("bench_press", 4, SetTarget(6..8, 2), 180, 82.5, Tempo(3, 1, 1, 0), superset = 1)
    private val bare = RoutineExercise("custom_1f0c-22", 3, SetTarget(30..30, 0), 60)

    @Test
    fun `a workout survives the round trip`() {
        assertEquals(listOf(full, bare), PlanCodec.decode(PlanCodec.encode(listOf(full, bare))))
        assertEquals(emptyList<RoutineExercise>(), PlanCodec.decode(PlanCodec.encode(emptyList())))
    }

    @Test
    fun `what cannot be read is skipped`() {
        val good = PlanCodec.encode(listOf(bare))
        assertEquals(listOf(bare), PlanCodec.decode("nonsense|$good|a;b;c;d;e;f;g;h;i|a;99;1;2;1;60;;;"))
    }
}
