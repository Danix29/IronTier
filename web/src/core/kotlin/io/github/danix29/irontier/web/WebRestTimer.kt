package io.github.danix29.irontier.web

import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.session.RestTimer
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow

/** Only remembers when the rest ends, so closing the app does not stop it. What to do then belongs to the screen. */
internal class WebRestTimer(private val clock: Clock, initial: RestPeriod? = null) : RestTimer {
    override val rest = MutableStateFlow(initial)

    override suspend fun start(duration: Duration) {
        rest.value = if (duration <= Duration.ZERO) null else RestPeriod(clock.instant() + duration, duration)
    }

    override suspend fun extend(by: Duration) {
        val current = rest.value ?: return
        val now = clock.instant()
        if (current.isOver(now)) return
        val endsAt = current.endsAt + by
        rest.value = if (endsAt <= now) null else RestPeriod(endsAt, current.total.plus(by))
    }

    override suspend fun stop() {
        rest.value = null
    }
}
