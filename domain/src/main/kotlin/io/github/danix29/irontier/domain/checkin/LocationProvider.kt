package io.github.danix29.irontier.domain.checkin

sealed interface LocationOutcome {
    data class Found(val fix: LocationFix) : LocationOutcome

    data object PermissionDenied : LocationOutcome

    /** Location is switched off in the system settings. */
    data object Disabled : LocationOutcome

    data object Unavailable : LocationOutcome
}

interface LocationProvider {
    /** Asks for one fix and releases the hardware. It never keeps listening. */
    suspend fun currentFix(): LocationOutcome
}
