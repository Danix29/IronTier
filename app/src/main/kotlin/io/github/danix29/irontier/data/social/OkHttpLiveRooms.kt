package io.github.danix29.irontier.data.social

import android.util.Log
import io.github.danix29.irontier.di.ApplicationScope
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveRoom
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RoomCode
import io.github.danix29.irontier.domain.social.RoomEnd
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Keeps a single WebSocket, and only while the user is in a room and looking at the app. */
@Singleton
internal class OkHttpLiveRooms @Inject constructor(
    client: OkHttpClient,
    private val api: SocialApi,
    private val vault: IdentityVault,
    private val preferences: SocialPreferences,
    @param:ApplicationScope private val scope: CoroutineScope,
) : LiveRooms {
    // Protocol pings are answered by Cloudflare without waking the room. A room has no overall time limit.
    private val client = client.newBuilder().pingInterval(PING_SECONDS, TimeUnit.SECONDS).callTimeout(0, TimeUnit.SECONDS).build()

    private val mutableState = MutableStateFlow<RoomState>(RoomState.Closed())
    override val state: StateFlow<RoomState> = mutableState.asStateFlow()

    private val mutableEvents = MutableSharedFlow<LiveEvent>(extraBufferCapacity = 64)
    override val events: Flow<LiveEvent> = mutableEvents.asSharedFlow()

    private val entering = Mutex()
    private val retryNow = Channel<Unit>(Channel.CONFLATED)

    /** Out of sight there is neither connection nor attempts: each ping would wake the radio up. */
    private val isForeground = MutableStateFlow(true)

    /** Guards [stay] together with [mutableState], so a late message can never reopen a room already left. */
    private val lock = Any()
    private var stay: Job? = null

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var ownId: String? = null

    override suspend fun create() {
        requireVisible()
        val response = api.send(vault.identity(), "POST", "/v1/rooms")
        val code = decodeOrThrow(RoomDto.serializer(), response.body).code
        join(RoomCode.parse(code) ?: throw SocialException(SocialError.UNAVAILABLE))
    }

    override suspend fun join(code: RoomCode) = entering.withLock {
        requireVisible()
        val identity = vault.identity()
        ownId = identity.id
        leave()
        val entered = CompletableDeferred<Unit>()
        val job = scope.launch(start = CoroutineStart.LAZY) { stayIn(code, identity, entered) }
        synchronized(lock) { stay = job }
        job.start()
        try {
            entered.await()
        } catch (error: Throwable) {
            leave()
            throw error
        }
    }

    override fun reconnect() {
        if ((state.value as? RoomState.Open)?.isConnected == false) retryNow.trySend(Unit)
    }

    override fun pause() {
        isForeground.value = false
    }

    override fun resume() {
        reconnect() // Before, so that whoever was only out of sight does not keep it for later.
        isForeground.value = true
    }

    override fun leave() = synchronized(lock) {
        stay?.cancel()
        stay = null
        socket?.close(NORMAL_CLOSURE, null)
        socket = null
        mutableState.value = RoomState.Closed()
    }

    /** The server does not send it back, so the user's own card is updated here. */
    override fun announce(set: LiveSet) {
        val id = ownId ?: return
        send(RoomMessage.SetDone(set))
        synchronized(lock) {
            mutableState.update { if (it is RoomState.Open) it.copy(room = it.room.after(LiveEvent.SetDone(id, set))) else it }
        }
    }

    override fun announceRest(seconds: Int) = send(RoomMessage.Rest(seconds.coerceIn(1, MAX_REST_SECONDS)))

    private fun send(message: RoomMessage) {
        val text = SocialJson.encodeToString(RoomMessage.serializer(), message)
        synchronized(lock) { if (state.value is RoomState.Open) socket?.send(text) }
    }

    private suspend fun requireVisible() {
        if (preferences.privacy.first().invisible) throw SocialException(SocialError.INVISIBLE)
    }

    /** Changes the state unless the calling job has been told to leave. */
    private suspend fun change(transform: (RoomState) -> RoomState) {
        val job = currentCoroutineContext()[Job]
        synchronized(lock) { if (job?.isActive == true) mutableState.update(transform) }
    }

    /** Runs for as long as the user is in the room, across lost connections. */
    private suspend fun stayIn(code: RoomCode, identity: Identity, entered: CompletableDeferred<Unit>) {
        var failures = 0
        var wasRepeated = false
        while (true) {
            isForeground.first { it }
            retryNow.tryReceive()
            val end = connect(code, currentOr(identity)) { event ->
                failures = 0
                wasRepeated = false
                change { current ->
                    val room = (current as? RoomState.Open)?.takeIf { it.code == code }?.room ?: LiveRoom()
                    RoomState.Open(code, room.after(event), isConnected = true)
                }
                entered.complete(Unit)
                mutableEvents.tryEmit(event)
            }
            if (end.isPaused || !isForeground.value) {
                failures = 0
                change { if (it is RoomState.Open) it.copy(isConnected = false) else it }
                continue
            }
            if (!wasRepeated && end.refusal != null && api.isWorthRepeating(end.refusal)) {
                wasRepeated = true
                continue
            }
            if (!entered.isCompleted) {
                entered.completeExceptionally(end.toException())
                return
            }
            val reason = end.reason()
            if (reason != null) {
                change { RoomState.Closed(reason) }
                return
            }
            change { if (it is RoomState.Open) it.copy(isConnected = false) else it }
            // After a while it stops trying by itself, so a forgotten room does not drain the battery.
            val pause = RETRY_SECONDS.getOrNull(failures++)
            if (pause == null) retryNow.receive() else withTimeoutOrNull(pause.seconds) { retryNow.receive() }
        }
    }

    /** A sync may have changed the key since the user entered. The id is the same. */
    private suspend fun currentOr(identity: Identity): Identity = try {
        vault.identity()
    } catch (_: SocialException) {
        identity
    }

    /** @property isPaused closed on purpose, although the app may already be in sight again. */
    private class End(
        val closeCode: Int? = null,
        val status: Int? = null,
        val refusal: ByteArray? = null,
        val error: Throwable? = null,
        val isPaused: Boolean = false,
    )

    private fun End.reason(): RoomEnd? = when {
        closeCode == CLOSE_REPLACED -> RoomEnd.REPLACED
        closeCode == CLOSE_EXPIRED || status == HTTP_NOT_FOUND -> RoomEnd.EXPIRED
        closeCode == CLOSE_POLICY || status == HTTP_CONFLICT || status == HTTP_UNAUTHORIZED -> RoomEnd.LOST
        else -> null
    }

    private fun End.toException(): SocialException =
        if (status != null && refusal != null) api.errorOf(status, refusal) else SocialException(SocialError.OFFLINE, error)

    /** Returns when the connection ends, whatever the reason. */
    private suspend fun connect(code: RoomCode, identity: Identity, onEvent: suspend (LiveEvent) -> Unit): End = coroutineScope {
        val frames = Channel<Any>(Channel.UNLIMITED)
        val connection = client.newWebSocket(
            api.signed(identity, "GET", "/v1/rooms/${code.value}/socket"),
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    frames.trySend(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(NORMAL_CLOSURE, null)
                    frames.trySend(End(closeCode = code))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val refusal = try {
                        response?.limitedBytes()
                    } catch (_: IOException) {
                        null
                    }
                    frames.trySend(End(status = response?.code, refusal = refusal ?: response?.let { ByteArray(0) }, error = t))
                }
            },
        )
        socket = connection
        val pausing = launch {
            isForeground.first { !it }
            frames.trySend(End(isPaused = true))
        }
        try {
            var frame = frames.receive()
            while (frame !is End) {
                (frame as String).toEvent()?.let { onEvent(it) }
                frame = frames.receive()
            }
            frame
        } finally {
            pausing.cancel()
            if (socket === connection) socket = null
            connection.close(NORMAL_CLOSURE, null)
        }
    }

    /** Null for what this version does not know. */
    private fun String.toEvent(): LiveEvent? = try {
        SocialJson.decodeFromString(RoomMessage.serializer(), this).toEvent()
    } catch (error: SerializationException) {
        Log.w("OkHttpLiveRooms", "unknown message: ${error.javaClass.simpleName}")
        null
    }

    private companion object {
        const val PING_SECONDS = 30L
        const val MAX_REST_SECONDS = 1_800
        const val NORMAL_CLOSURE = 1000
        const val CLOSE_POLICY = 1008
        const val CLOSE_REPLACED = 4000
        const val CLOSE_EXPIRED = 4001
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_NOT_FOUND = 404
        const val HTTP_CONFLICT = 409
        val RETRY_SECONDS = listOf(1, 2, 4, 8, 15, 30, 60)
    }
}
