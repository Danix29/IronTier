package io.github.danix29.irontier.domain.social

/** @property amount repetitions, or seconds in timed exercises. */
data class LiveSet(val exerciseId: String, val weightKg: Double, val amount: Int, val rir: Int, val isRecord: Boolean)

/** What the room broadcasts. The server, not the sender, says who each event is from. */
sealed interface LiveEvent {
    /** Everyone inside, by id. First event after connecting. */
    data class Present(val names: Map<String, String>) : LiveEvent

    data class Joined(val userId: String, val name: String) : LiveEvent

    data class Left(val userId: String) : LiveEvent

    data class SetDone(val userId: String, val set: LiveSet) : LiveEvent

    /** A member starts resting. */
    data class Rest(val userId: String, val seconds: Int) : LiveEvent
}

data class LiveMember(val id: String, val name: String, val lastSet: LiveSet? = null, val sets: Int = 0)

data class LiveRoom(val members: List<LiveMember> = emptyList()) {
    fun after(event: LiveEvent): LiveRoom = when (event) {
        is LiveEvent.Present -> LiveRoom(event.names.map { (id, name) -> find(id) ?: LiveMember(id, name) })
        is LiveEvent.Joined -> if (find(event.userId) != null) this else LiveRoom(members + LiveMember(event.userId, event.name))
        is LiveEvent.Left -> LiveRoom(members.filterNot { it.id == event.userId })
        is LiveEvent.SetDone -> LiveRoom(
            members.map { if (it.id == event.userId) it.copy(lastSet = event.set, sets = it.sets + 1) else it },
        )
        is LiveEvent.Rest -> this
    }

    private fun find(id: String): LiveMember? = members.firstOrNull { it.id == id }
}
