package io.github.danix29.irontier.domain.social

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class SocialError {
    OFFLINE,
    /** The server failed or is out of its free quota. */
    UNAVAILABLE,
    TOO_MANY_REQUESTS,
    OWN_CODE,
    UNKNOWN_CODE,
    TOO_MANY_FRIENDS,
    /** The other person has too many requests to answer. */
    REQUESTS_FULL,
    INVISIBLE,
    /** Deleted, expired or no longer shared. */
    NOT_FOUND,
    ROOM_FULL,
    /** The key in the phone cannot be read any more: only the recovery key brings the identity back. */
    IDENTITY_LOST,
    REJECTED,
}

class SocialException(val error: SocialError, cause: Throwable? = null) : Exception(error.name, cause)

/** Online identity. Nothing here or below touches the network while [account] is null. All actions may throw [SocialException]. */
interface SocialAccountRepository {
    /** Null while online mode is off, which is the default. */
    val account: Flow<SocialAccount?>
    val privacy: Flow<SocialPrivacy>

    /** Turns online mode on with a new identity. */
    suspend fun join(name: String)

    /** Turns online mode on with an identity from another phone. */
    suspend fun restore(key: RecoveryKey, name: String)
    suspend fun recoveryKey(): RecoveryKey

    /** Takes effect on the phone at once, even offline, and reaches the server before anything else is sent. */
    suspend fun save(privacy: SocialPrivacy)
    suspend fun rename(name: String)

    /** Deletes the account and everything on the server, then turns online mode off. */
    suspend fun leave()
}

/** Friends and their activity. Flows read the copy stored on the phone, so they also work offline. */
interface CircleRepository {
    val circle: Flow<Circle>

    /** Newest first. */
    val feed: Flow<List<FeedEntry>>

    /** What friends see of the user, computed on the phone. Null without a profile. */
    val snapshot: Flow<SocialSnapshot?>

    /** Null without a challenge this week. */
    val challenge: Flow<WeeklyChallenge?>
    val lastSync: Flow<Instant?>

    /** Sends what is pending and downloads what changed. */
    suspend fun sync()

    /** Queues a session just finished and tries to send it in the background. Never fails. */
    suspend fun share(sessionId: Long)

    suspend fun invite(code: FriendCode)
    suspend fun accept(id: String)

    /** Ends a friendship, or rejects or cancels a request. */
    suspend fun remove(id: String)

    /** Downloads the photo. It is not stored. */
    suspend fun photo(entry: FeedEntry): ByteArray
}

interface GhostRepository {
    val rival: Flow<GhostRival?>

    /** Downloads the session once. Racing needs no connection afterwards. */
    suspend fun challenge(entry: FeedEntry)
    suspend fun dismiss()
}

sealed interface RoomState {
    /** @property end why the last room closed by itself. */
    data class Closed(val end: RoomEnd? = null) : RoomState
    data class Open(val code: RoomCode, val room: LiveRoom, val isConnected: Boolean) : RoomState
}

enum class RoomEnd {
    EXPIRED,
    /** The user entered from another phone. */
    REPLACED,
    LOST,
}

/** One connection at most, open only while the user is in a room. */
interface LiveRooms {
    val state: StateFlow<RoomState>

    /** Events from the others, only for those listening at that moment. */
    val events: Flow<LiveEvent>

    /** Creates a room and enters it. */
    suspend fun create()
    suspend fun join(code: RoomCode)

    /** Tries again at once after losing the connection. */
    fun reconnect()

    /** Without connection while nobody looks at the app. The user is still in the room, which waits for them for a while. */
    fun pause()
    fun resume()
    fun leave()

    /** Both do nothing outside a room. */
    fun announce(set: LiveSet)
    fun announceRest(seconds: Int)
}

/** Discreet signals for what happens in the room. */
interface RoomSignals {
    suspend fun partnerRests()
    suspend fun partnerRecord()
}
