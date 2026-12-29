package io.github.danix29.irontier.data.social

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.data.social.FakeBackend.Companion.error
import io.github.danix29.irontier.data.social.FakeBackend.Companion.json
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RecoveryKey
import io.github.danix29.irontier.domain.social.RoomCode
import io.github.danix29.irontier.domain.social.RoomEnd
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialError
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OkHttpLiveRoomsTest {
    private val folder = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "rooms-${System.nanoTime()}")
    private val steps = StepDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + steps)
    private val backend = FakeBackend()
    private val dataStore = dataStoreIn(folder)
    private val preferences = SocialPreferences(dataStore)
    private val cipher = FakeSeedCipher()
    private val vault = IdentityVault(preferences, cipher)
    private val client = OkHttpClient()
    private val rooms = OkHttpLiveRooms(client, SocialApi(client, backend.server.url("/"), CLOCK), vault, preferences, scope)
    private val key = RecoveryKey(ByteArray(32) { 7 })
    private val me = ClassicIdentity(key.seed).id
    private val code = RoomCode("ABC234")
    private val path = "GET /v1/rooms/ABC234/socket"

    /** The other end of each connection, in order. */
    private val sockets = LinkedBlockingQueue<WebSocket>()
    private val received = LinkedBlockingQueue<String>()

    private val upgrade = MockResponse.Builder().webSocketUpgrade(
        object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("""{"t":"here","m":[["$me","Dani"],["ana","Ana"]]}""")
                sockets += webSocket
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                received += text
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                received += "closed $code"
                webSocket.close(code, null)
            }
        },
    ).build()

    @Before
    fun setUp() = runBlocking {
        vault.keep(key, SocialAccount(me, "Dani", FriendCode("IRON-7K9P")))
        backend.answers[path] = { upgrade }
    }

    @After
    fun close() {
        rooms.leave()
        scope.cancel()
        client.dispatcher.cancelAll()
        backend.server.close()
    }

    private fun next(): String? = received.poll(5, TimeUnit.SECONDS)
    private fun socket(): WebSocket = sockets.poll(5, TimeUnit.SECONDS)!!
    private suspend fun open(condition: (RoomState.Open) -> Boolean) =
        rooms.state.await { it is RoomState.Open && condition(it) } as RoomState.Open

    @Test
    fun `entering shows who is inside, with a signed request`() = runTest {
        rooms.join(code)

        assertEquals(listOf("Dani", "Ana"), open { it.isConnected }.room.members.map { it.name })
        assertTrue(backend.requests.single().headers["Authorization"]!!.startsWith("IronTier $me."))
    }

    @Test
    fun `sets and rests travel in short messages`() = runTest {
        rooms.join(code)

        rooms.announce(LiveSet("bench_press", 82.5, 8, 1, isRecord = true))
        rooms.announceRest(120)

        assertEquals("""{"t":"set","ex":"bench_press","w":82.5,"r":8,"rir":1,"pr":true}""", next())
        assertEquals("""{"t":"rest","s":120}""", next())
        assertEquals("the own card is updated too", 1, open { true }.room.members.first { it.id == me }.sets)
    }

    @Test
    fun `what the others do arrives as events, and unknown messages are ignored`() = runTest {
        rooms.join(code)
        val event = scope.async(start = CoroutineStart.UNDISPATCHED) { rooms.events.first { it is LiveEvent.SetDone } }
        val socket = socket()

        socket.send("""{"t":"dance","u":"ana"}""")
        socket.send("nonsense")
        socket.send("""{"t":"set","ex":"back_squat","w":100,"r":5,"rir":2,"pr":true,"u":"ana"}""")

        assertEquals(LiveEvent.SetDone("ana", LiveSet("back_squat", 100.0, 5, 2, true)), flow { emit(event.await()) }.await { true })
        assertEquals(1, open { it.room.members.last().sets == 1 }.room.members.last().sets)
    }

    @Test
    fun `a lost connection comes back by itself and keeps what was seen`() = runTest {
        rooms.join(code)
        val first = socket()
        first.send("""{"t":"set","ex":"back_squat","w":100,"r":5,"rir":2,"pr":false,"u":"ana"}""")
        open { it.room.members.last().sets == 1 }

        first.close(1001, null)
        open { !it.isConnected }
        rooms.reconnect()

        assertEquals(1, open { it.isConnected }.room.members.last().sets)
        assertEquals(2, backend.requests.size)
    }

    @Test
    fun `a key that changes with somebody in a room signs the next connection`() = runTest {
        dataStore.edit { it.remove(booleanPreferencesKey("social_hybrid")) }
        val updated = IdentityVault(preferences, cipher)
        val rooms = OkHttpLiveRooms(client, SocialApi(client, backend.server.url("/"), CLOCK), updated, preferences, scope)
        rooms.join(code)
        val first = socket()

        updated.upgraded(me)
        first.close(1001, null)
        rooms.state.await { it is RoomState.Open && !it.isConnected }
        rooms.reconnect()
        rooms.state.await { it is RoomState.Open && it.isConnected }

        assertEquals(listOf(null, "ed25519+mldsa44"), backend.requests.map { it.headers["X-Auth-Alg"] })
        rooms.leave()
    }

    @Test
    fun `out of sight the connection closes and nothing tries to open it again`() = runTest {
        rooms.join(code)
        socket()

        rooms.pause()

        assertEquals("closed 1000", next())
        assertEquals("the user is still in the room", code, open { !it.isConnected }.code)
        rooms.reconnect()
        assertNull(sockets.poll(1_500, TimeUnit.MILLISECONDS))
        assertEquals(1, backend.requests.size)

        rooms.resume()

        assertEquals(2, open { it.isConnected }.room.members.size)
        assertNull("only once", sockets.apply { poll(5, TimeUnit.SECONDS) }.poll(1_500, TimeUnit.MILLISECONDS))
        assertEquals(2, backend.requests.size)
    }

    @Test
    fun `a connection lost out of sight waits for the user`() = runTest {
        rooms.join(code)
        socket().close(1001, null)
        open { !it.isConnected }

        rooms.pause()
        assertNull(sockets.poll(2_500, TimeUnit.MILLISECONDS))

        rooms.resume()
        open { it.isConnected }
    }

    @Test
    fun `a request the network repeated by itself is signed again`() = runTest {
        var refusals = 1
        backend.answers[path] = { if (refusals-- > 0) error(401, "replayed") else upgrade }

        rooms.join(code)

        assertTrue(open { true }.isConnected)
    }

    @Test
    fun `an expired room closes for good`() = runTest {
        rooms.join(code)

        socket().close(4001, "expired")

        assertEquals(RoomState.Closed(RoomEnd.EXPIRED), rooms.state.await { it is RoomState.Closed })
        assertEquals(1, backend.requests.size)
    }

    @Test
    fun `a room that does not exist or is full is reported when entering`() = runTest {
        backend.answers[path] = { error(404, "not_found") }
        assertEquals(SocialError.NOT_FOUND, failureOf { rooms.join(code) })
        backend.answers[path] = { error(409, "room_full") }
        assertEquals(SocialError.ROOM_FULL, failureOf { rooms.join(code) })

        assertEquals(RoomState.Closed(), rooms.state.value)
    }

    @Test
    fun `leaving closes the connection and sends nothing more`() = runTest {
        rooms.join(code)
        socket()

        rooms.leave()
        rooms.announceRest(60)

        assertEquals("closed 1000", next())
        assertNull(received.poll(300, TimeUnit.MILLISECONDS))
        assertEquals(RoomState.Closed(), rooms.state.value)
    }

    @Test
    fun `creating a room enters it`() = runTest {
        backend.answers["POST /v1/rooms"] = { json("""{"code":"ABC234"}""", 201) }

        rooms.create()

        assertEquals(code, open { it.isConnected }.code)
    }

    @Test
    fun `every connection may be signed again once, not only the first`() = runTest {
        var answers = 0
        backend.answers[path] = { if (answers++ % 2 == 0) error(401, "replayed") else upgrade }
        rooms.join(code)

        socket().close(1001, null)
        open { !it.isConnected }

        assertTrue(rooms.state.await { it is RoomState.Closed || (it as RoomState.Open).isConnected } is RoomState.Open)
    }

    /** The screen goes away and comes back before the connection has had time to notice. */
    @Test
    fun `turning the phone is not a lost connection`() = runTest {
        rooms.join(code)
        socket()

        steps.isHeld = true
        rooms.pause()
        steps.next()
        rooms.resume()
        steps.release()

        assertNotNull("without the wait of a lost connection", sockets.poll(700, TimeUnit.MILLISECONDS))
    }

    /** Lets a test decide when the work in the background goes on. */
    private class StepDispatcher : CoroutineDispatcher() {
        private val waiting = LinkedBlockingQueue<Runnable>()

        @Volatile
        var isHeld = false

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (isHeld) waiting += block else Dispatchers.Default.dispatch(context, block)
        }

        fun next() = waiting.poll(5, TimeUnit.SECONDS)!!.run()

        fun release() {
            isHeld = false
            while (true) (waiting.poll() ?: return).run()
        }
    }
}
