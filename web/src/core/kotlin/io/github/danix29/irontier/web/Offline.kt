package io.github.danix29.irontier.web

import io.github.danix29.irontier.domain.social.Circle
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RoomCode
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialSnapshot
import io.github.danix29.irontier.domain.social.WeeklyChallenge
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/** The web app has no online mode: a session behaves as it does on Android while that mode is off. */
internal object Offline : GhostRepository, LiveRooms, CircleRepository {
    override val rival: Flow<GhostRival?> = flowOf(null)

    override suspend fun challenge(entry: FeedEntry) = unavailable()

    override suspend fun dismiss() = Unit

    override val state = MutableStateFlow<RoomState>(RoomState.Closed())
    override val events: Flow<LiveEvent> = emptyFlow()

    override suspend fun create() = unavailable()

    override suspend fun join(code: RoomCode) = unavailable()

    override fun reconnect() = Unit

    override fun pause() = Unit

    override fun resume() = Unit

    override fun leave() = Unit

    override fun announce(set: LiveSet) = Unit

    override fun announceRest(seconds: Int) = Unit

    override val circle: Flow<Circle> = emptyFlow()
    override val feed: Flow<List<FeedEntry>> = flowOf(emptyList())
    override val snapshot: Flow<SocialSnapshot?> = flowOf(null)
    override val challenge: Flow<WeeklyChallenge?> = flowOf(null)
    override val lastSync: Flow<Instant?> = flowOf(null)

    override suspend fun sync() = Unit

    override suspend fun share(sessionId: Long) = Unit

    override suspend fun invite(code: FriendCode) = unavailable()

    override suspend fun accept(id: String) = unavailable()

    override suspend fun remove(id: String) = unavailable()

    override suspend fun photo(entry: FeedEntry): ByteArray = unavailable()

    private fun unavailable(): Nothing = throw SocialException(SocialError.UNAVAILABLE)
}
