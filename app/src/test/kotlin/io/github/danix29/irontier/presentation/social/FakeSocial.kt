package io.github.danix29.irontier.presentation.social

import io.github.danix29.irontier.domain.social.Circle
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveMember
import io.github.danix29.irontier.domain.social.LiveRoom
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RecoveryKey
import io.github.danix29.irontier.domain.social.RoomCode
import io.github.danix29.irontier.domain.social.RoomSignals
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialPrivacy
import io.github.danix29.irontier.domain.social.SocialSnapshot
import io.github.danix29.irontier.domain.social.WeeklyChallenge
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.yield

/** Friends, ghosts and rooms in memory. Set [failure] to make every request fail. */
internal class FakeSocial :
    CircleRepository,
    GhostRepository,
    LiveRooms,
    RoomSignals {
    override val circle = MutableStateFlow(Circle())
    override val feed = MutableStateFlow(emptyList<FeedEntry>())
    override val snapshot = MutableStateFlow<SocialSnapshot?>(null)
    override val challenge = MutableStateFlow<WeeklyChallenge?>(null)
    override val lastSync = MutableStateFlow<Instant?>(null)
    override val rival = MutableStateFlow<GhostRival?>(null)
    override val state = MutableStateFlow<RoomState>(RoomState.Closed())
    override val events = MutableSharedFlow<LiveEvent>()

    var failure: SocialError? = null
    var syncs = 0
    var isPaused = false
    val shared = mutableListOf<Long>()
    val announced = mutableListOf<LiveSet>()
    val rests = mutableListOf<Int>()
    val signals = mutableListOf<String>()

    private fun request() {
        failure?.let { throw SocialException(it) }
    }

    fun open() {
        val room = LiveRoom(listOf(LiveMember(ME.id, ME.name), LiveMember("ana", "Ana")))
        state.value = RoomState.Open(RoomCode("ABC234"), room, isConnected = true)
    }

    override suspend fun sync() {
        syncs++
        request()
    }

    override suspend fun share(sessionId: Long) {
        yield() // Like the database, it only goes on while the caller is alive.
        shared += sessionId
    }

    override suspend fun invite(code: FriendCode) = request()
    override suspend fun accept(id: String) = request()
    override suspend fun remove(id: String) = request()

    override suspend fun photo(entry: FeedEntry): ByteArray {
        request()
        return byteArrayOf(1)
    }

    override suspend fun challenge(entry: FeedEntry) = request()

    override suspend fun dismiss() {
        yield()
        rival.value = null
    }

    override suspend fun create() = open()
    override suspend fun join(code: RoomCode) = open()
    override fun reconnect() = Unit

    override fun pause() {
        isPaused = true
    }

    override fun resume() {
        isPaused = false
    }

    override fun leave() {
        state.value = RoomState.Closed()
    }

    override fun announce(set: LiveSet) {
        if (state.value is RoomState.Open) announced += set
    }

    override fun announceRest(seconds: Int) {
        if (state.value is RoomState.Open) rests += seconds
    }

    override suspend fun partnerRests() {
        signals += "rest"
    }

    override suspend fun partnerRecord() {
        signals += "record"
    }
}

internal class FakeAccount(initial: SocialAccount? = null) : SocialAccountRepository {
    override val account = MutableStateFlow(initial)
    override val privacy = MutableStateFlow(SocialPrivacy())
    var failure: SocialError? = null

    /** Privacy settings in the order they were saved. Each one waits for [answer]. */
    val saved = mutableListOf<SocialPrivacy>()
    var answer: CompletableDeferred<Unit> = CompletableDeferred(Unit)

    private fun request() {
        failure?.let { throw SocialException(it) }
    }

    override suspend fun join(name: String) {
        request()
        account.value = ME.copy(name = name)
    }

    override suspend fun restore(key: RecoveryKey, name: String) = join(name)
    override suspend fun recoveryKey() = KEY

    override suspend fun save(privacy: SocialPrivacy) {
        this.privacy.value = privacy
        saved += privacy
        answer.await()
        request()
    }

    override suspend fun rename(name: String) = join(name)

    override suspend fun leave() {
        request()
        account.value = null
    }
}

internal val ME = SocialAccount("me", "Dani", FriendCode("IRON-7K9P"))
internal val KEY = RecoveryKey(ByteArray(32) { it.toByte() })
