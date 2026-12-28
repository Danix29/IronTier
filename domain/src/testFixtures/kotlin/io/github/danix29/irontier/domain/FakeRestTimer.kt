package io.github.danix29.irontier.domain

import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.session.RestTimer
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow

class FakeRestTimer(private val clock: Clock) : RestTimer {
    override val rest = MutableStateFlow<RestPeriod?>(null)

    override suspend fun start(duration: Duration) {
        rest.value = RestPeriod(clock.instant() + duration, duration)
    }

    override suspend fun extend(by: Duration) {
        rest.value = rest.value?.let { RestPeriod(it.endsAt + by, it.total + by) }
    }

    override suspend fun stop() {
        rest.value = null
    }
}
