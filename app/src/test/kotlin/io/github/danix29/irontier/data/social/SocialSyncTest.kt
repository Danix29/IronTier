package io.github.danix29.irontier.data.social

import android.content.Context
import android.graphics.Bitmap
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.data.inMemoryDatabase
import io.github.danix29.irontier.data.local.PhotoStore
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.repository.RoomCheckInRepository
import io.github.danix29.irontier.data.repository.RoomExerciseRepository
import io.github.danix29.irontier.data.repository.RoomGymProfileRepository
import io.github.danix29.irontier.data.repository.RoomWorkoutRepository
import io.github.danix29.irontier.data.social.FakeBackend.Companion.FEED
import io.github.danix29.irontier.data.social.FakeBackend.Companion.FRIENDS
import io.github.danix29.irontier.data.social.FakeBackend.Companion.PRIVATE
import io.github.danix29.irontier.data.social.FakeBackend.Companion.REGISTER
import io.github.danix29.irontier.data.social.FakeBackend.Companion.SESSION
import io.github.danix29.irontier.data.social.FakeBackend.Companion.SETTINGS
import io.github.danix29.irontier.data.social.FakeBackend.Companion.SUMMARY
import io.github.danix29.irontier.data.social.FakeBackend.Companion.error
import io.github.danix29.irontier.data.social.FakeBackend.Companion.json
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.ObserveSnapshot
import io.github.danix29.irontier.domain.social.RecoveryKey
import io.github.danix29.irontier.domain.social.SnapshotFactory
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialPrivacy
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.DayOfWeek
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The whole online mode over a real database and a local server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SocialSyncTest {
    private val folder = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "social-${System.nanoTime()}")
    private val database = inMemoryDatabase()
    private val dataStore = dataStoreIn(folder)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val backend = FakeBackend()
    private val cipher = FakeSeedCipher()

    private val profiles = UserPreferencesStore(dataStore)
    private val workouts = RoomWorkoutRepository(database.workouts())
    private val exercises = RoomExerciseRepository(database.exercises())
    private val checkIns = RoomCheckInRepository(database.checkIns(), PhotoStore(File(folder, "photos")))
    private val dao = database.social()

    private val client = OkHttpClient()
    private val preferences = SocialPreferences(dataStore)
    private val vault = IdentityVault(preferences, cipher)
    private val api = SocialApi(client, backend.server.url("/"), CLOCK)
    private val snapshots =
        ObserveSnapshot(profiles, exercises, workouts, SnapshotFactory(TierCalculator(), ZoneOffset.UTC), CLOCK, ZoneOffset.UTC)
    private val sender =
        SocialSender(preferences, vault, api, dao, workouts, exercises, checkIns, snapshots, SharedPhotoCompressor(), CLOCK)
    private val rooms = OkHttpLiveRooms(client, api, vault, preferences, scope)
    private val account = CloudAccountRepository(preferences, vault, api, dao, sender, rooms)
    private val crowd = CloudCrowd(preferences, profiles, vault, api, dao, sender, scope)
    private val gyms = RoomGymProfileRepository(database.gyms(), profiles, crowd)
    private val circle = CloudCircleRepository(preferences, vault, api, dao, sender, crowd, snapshots, scope, CLOCK, ZoneOffset.UTC)
    private val ghosts = CloudGhostRepository(vault, api, dao)

    @Before
    fun setUp() = runBlocking { profiles.save(PROFILE) }

    @After
    fun close() {
        runBlocking { scope.coroutineContext.job.cancelAndJoin() } // The database must outlive the work in the background.
        backend.server.close()
        database.close()
    }

    private val photo = ByteArrayOutputStream().also {
        Bitmap.createBitmap(1080, 810, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it)
    }.toByteArray()

    private suspend fun train(): Long {
        val id = workouts.startSession(NOW.minusSeconds(3_600), checkIns.add(FIX, photo), WORKOUT)
        workouts.add(listOf(performedSet(id, at = NOW.minusSeconds(3_000))))
        workouts.finishSession(id, NOW.minusSeconds(60))
        return id
    }

    private suspend fun awaitOutbox(size: Int) = flow {
        while (true) {
            emit(dao.pending().size)
            delay(20)
        }
    }.await { it == size }

    private fun trainingCalls() = backend.calls.filter { it == SESSION || it == SUMMARY || "/photo" in it }

    @Test
    fun `while online mode is off nothing reaches the network`() = runTest {
        circle.share(train())
        circle.sync()
        circle.invite(FriendCode("IRON-ABCD"))
        account.save(SocialPrivacy(sharePhotos = true))

        assertEquals(emptyList<String>(), backend.calls)
        assertNull(account.account.first())
        assertEquals("nothing is queued either", emptyList<Long>(), dao.pending())
    }

    @Test
    fun `joining registers a new key with everything private and hides the seed`() = runTest {
        account.join("  Dani\u200B ")

        assertEquals("the server already starts with the private defaults", listOf(REGISTER), backend.calls)
        assertTrue(backend.bodyOf(REGISTER).contains("\"name\":\"Dani\""))
        assertEquals(SocialPrivacy(), account.privacy.first())
        assertEquals("IRON-7K9P", account.account.first()?.code?.value)
        val stored = dataStore.data.first()[byteArrayPreferencesKey("social_seed")]!!
        assertFalse(stored.contentEquals(account.recoveryKey().seed))
    }

    @Test
    fun `a finished session is sent once, with nothing private in it`() = runTest {
        account.join("Dani")

        circle.share(train())
        awaitOutbox(0)
        circle.sync()

        assertEquals(listOf(SESSION, SUMMARY), trainingCalls())
        val session = backend.bodyOf(SESSION)
        assertTrue(session, session.contains("\"gymVerified\":true"))
        assertTrue(session, session.contains("\"location\":null"))
        assertTrue(session, session.contains("\"id\":${NOW.minusSeconds(3_600).toEpochMilli()}"))
        assertFalse(session, session.contains("61.5"))
        assertTrue(backend.bodyOf(SUMMARY).contains("\"bodyWeightKg\":null"))
    }

    @Test
    fun `offline sessions wait and leave with the next sync`() = runTest {
        account.join("Dani")
        backend.answers[SESSION] = { error(503, "unavailable") }
        val id = train()
        circle.share(id)
        assertEquals(SocialError.UNAVAILABLE, failureOf { circle.sync() })
        assertEquals(listOf(id), dao.pending())

        backend.answers.remove(SESSION)
        circle.sync()

        assertEquals(emptyList<Long>(), dao.pending())
        assertNotNull(circle.lastSync.first())
    }

    private val occupancyPath = "/v1/gyms/${GymCatalog.BASIC_FIT_HILADOS.id}/occupancy"

    private fun report(gymId: String = GymCatalog.BASIC_FIT_HILADOS.id) =
        OccupancyReport(gymId, DayOfWeek.MONDAY, 19, OccupancyLevel.FULL, NOW)

    @Test
    fun `how full the gym is stays on the phone without the online mode`() = runTest {
        gyms.addReport(report())
        assertEquals(1, gyms.occupancyReports.first().size)
        assertEquals(emptyList<String>(), backend.calls)
        assertEquals(emptyList<SharedOccupancy>(), gyms.sharedOccupancy.first())
    }

    @Test
    fun `online it is added without a name, except for private gyms`() = runTest {
        account.join("Dani")
        gyms.addReport(report("gym_garage"))
        gyms.addReport(report())
        flow {
            while (true) {
                emit("POST $occupancyPath" in backend.calls)
                delay(20)
            }
        }.await { it }

        assertEquals("""{"day":1,"hour":19,"percent":95}""", backend.bodyOf("POST $occupancyPath"))
        assertEquals(1, backend.calls.count { "/gyms/" in it })
    }

    @Test
    fun `what others report arrives with the synchronisation`() = runTest {
        account.join("Dani")
        backend.answers["GET $occupancyPath"] = {
            FakeBackend.json("""{"gymId":"${GymCatalog.BASIC_FIT_HILADOS.id}","hours":[{"day":1,"hour":19,"reports":4,"percent":80}]}""", etag = "W/\"c\"")
        }
        circle.sync()
        assertEquals(
            listOf(SharedOccupancy(GymCatalog.BASIC_FIT_HILADOS.id, DayOfWeek.MONDAY, 19, 80, 4)),
            gyms.sharedOccupancy.first(),
        )
        account.leave()
        assertEquals(emptyList<SharedOccupancy>(), gyms.sharedOccupancy.first())
    }

    @Test
    fun `a session the server refuses does not block the rest`() = runTest {
        account.join("Dani")
        backend.answers[SESSION] = { error(400, "invalid_request") }
        circle.share(train())
        awaitOutbox(0)

        circle.sync()

        assertTrue(FEED in backend.calls)
    }

    @Test
    fun `invisible mode sends the setting and nothing else`() = runTest {
        account.join("Dani")
        account.save(SocialPrivacy(invisible = true))

        val hidden = train()
        circle.share(hidden)
        circle.sync()
        account.save(SocialPrivacy())
        circle.sync()

        assertFalse("trained in private stays private", SESSION in backend.calls)
        assertNotNull(workouts.finishedSession(hidden))
        assertEquals(SocialError.INVISIBLE, failureOf { account.save(SocialPrivacy(invisible = true)); rooms.create() })
    }

    @Test
    fun `a privacy change made offline reaches the server before anything else`() = runTest {
        account.join("Dani")
        backend.answers[SETTINGS] = { error(503, "unavailable") }
        assertEquals(SocialError.UNAVAILABLE, failureOf { account.save(SocialPrivacy(hideLocation = false)) })
        assertFalse("the phone obeys at once", account.privacy.first().hideLocation)
        backend.answers.remove(SETTINGS)
        backend.requests.clear()

        circle.share(train())
        awaitOutbox(0)

        assertEquals(SETTINGS, backend.calls.first())
        assertTrue(backend.bodyOf(SESSION).contains("\"location\":{\"latitude\":40.4168"))
    }

    @Test
    fun `a change made while another one travels is sent too`() = runTest {
        account.join("Dani")
        val arrived = CountDownLatch(1)
        val answer = CountDownLatch(1)
        backend.answers[SETTINGS] = {
            arrived.countDown()
            answer.await(5, TimeUnit.SECONDS)
            json("", 204)
        }
        val first = scope.async { account.save(SocialPrivacy(sharePhotos = true)) }
        assertTrue(arrived.await(5, TimeUnit.SECONDS))
        val second = scope.async(start = CoroutineStart.UNDISPATCHED) { account.save(SocialPrivacy(sharePhotos = true, invisible = true)) }
        account.privacy.await { it.invisible }

        answer.countDown()
        first.await()
        second.await()

        assertEquals(2, backend.calls.count { it == SETTINGS })
        assertTrue(backend.bodyOf(SETTINGS).contains("\"invisible\":true"))
    }

    @Test
    fun `an invisible name is refused before it is kept, so it cannot block the next syncs`() = runTest {
        assertEquals(SocialError.REJECTED, failureOf { account.join("\u200B") })
        assertNull(account.account.first())
        account.join("Dani")
        assertEquals(SocialError.REJECTED, failureOf { account.rename(" \u200B\u2060 ") })
        assertEquals("Dani", account.account.first()?.name)

        circle.sync()

        assertFalse(SETTINGS in backend.calls)
        assertTrue(FEED in backend.calls)
    }

    @Test
    fun `a request the network repeated by itself is signed again`() = runTest {
        account.join("Dani")
        var refusals = 1
        backend.answers[SETTINGS] = { if (refusals-- > 0) error(401, "replayed") else json("", 204) }

        account.rename("Daniel")

        assertEquals(2, backend.calls.count { it == SETTINGS })
        assertNotNull(account.account.first())
    }

    @Test
    fun `the photo only leaves when the user allows it, small and clean`() = runTest {
        account.join("Dani")
        account.save(SocialPrivacy(sharePhotos = true))

        circle.share(train())
        awaitOutbox(0)

        val upload = backend.requests.single { it.target.endsWith("/photo") }
        assertEquals("PUT /v1/sessions/${NOW.minusSeconds(3_600).toEpochMilli()}/photo", "${upload.method} ${upload.target}")
        assertEquals("image/webp", upload.headers["Content-Type"])
        val webp = upload.body!!.toByteArray()
        assertTrue(webp.size <= 60 * 1024)
        assertArrayEquals(webp, cleanWebp(webp))
    }

    @Test
    fun `friends and feed are downloaded once and then read offline`() = runTest {
        account.join("Dani")
        backend.answers[FRIENDS] = {
            if (it.headers["If-None-Match"] == "W/\"f\"") json("", 304) else json(friends(calves = 0.1), etag = "W/\"f\"")
        }
        backend.answers[FEED] = { json(FEED_JSON) }

        circle.sync()
        circle.sync()
        backend.server.close()

        assertEquals(SocialError.OFFLINE, failureOf { circle.sync() })
        val friend = circle.circle.first().friends.single()
        assertEquals("Ana", friend.name)
        assertEquals(mapOf(MuscleGroup.CHEST to 0.6, MuscleGroup.LATS to 0.6, MuscleGroup.CALVES to 0.1), friend.snapshot?.muscleScores)
        assertEquals("Pierna", circle.feed.first().single().title)
    }

    @Test
    fun `the challenge does not change during the week`() = runTest {
        account.join("Dani")
        backend.answers[FRIENDS] = { json(friends(calves = 0.1)) }
        circle.sync()
        assertEquals(MuscleGroup.CALVES, circle.challenge.first()?.goal?.muscle)

        backend.answers[FRIENDS] = { json(friends(calves = 2.0)) }
        circle.sync()

        assertEquals(MuscleGroup.CALVES, circle.challenge.first()?.goal?.muscle)
    }

    @Test
    fun `answers the app does not understand are ignored`() = runTest {
        account.join("Dani")
        backend.answers[FRIENDS] = { json("""{"friends":"none"}""") }
        backend.answers[FEED] = { json("not json") }

        circle.sync()

        assertEquals(emptyList<Any>(), circle.circle.first().friends)
        assertEquals(emptyList<Any>(), circle.feed.first())
    }

    @Test
    fun `a ghost is downloaded once and stays on the phone`() = runTest {
        account.join("Dani")
        val entry = SocialJson.decodeFromString(FeedDto.serializer(), FEED_JSON).sessions.single().toDomain()
        backend.answers["GET /v1/users/${entry.userId}/sessions/${entry.sessionId}/ghost"] = {
            json(
                """{"title":"Pierna","completedAt":5,"exercises":[{"exerciseId":"back_squat","name":"Sentadilla",
                "sets":[{"weightKg":100,"reps":5,"seconds":0,"rir":1,"oneRepMaxKg":120}]}]}""",
            )
        }

        ghosts.challenge(entry)
        backend.server.close()

        val rival = ghosts.rival.first()!!
        assertEquals("Ana", rival.name)
        assertEquals(100.0, rival.workout.reference("back_squat", 0)?.weightKg)
        ghosts.dismiss()
        assertNull(ghosts.rival.first())
    }

    @Test
    fun `a photo opened again is not downloaded again`() = runTest {
        account.join("Dani")
        val entry = SocialJson.decodeFromString(FeedDto.serializer(), FEED_JSON).sessions.single().toDomain()
        val path = "GET /v1/users/${entry.userId}/sessions/${entry.sessionId}/photo"
        backend.answers[path] = {
            if (it.headers["If-None-Match"] == "W/\"p\"") json("", 304) else json("photo", etag = "W/\"p\"")
        }

        val (first, second) = circle.photo(entry) to circle.photo(entry)

        assertEquals("photo", first.decodeToString())
        assertArrayEquals(first, second)
        assertEquals(listOf(null, "W/\"p\""), backend.requests.filter { it.target.endsWith("/photo") }.map { it.headers["If-None-Match"] })
        backend.answers[path] = { error(404, "not_found") }
        assertEquals("gone is gone, although there is a copy", SocialError.NOT_FOUND, failureOf { circle.photo(entry) })
    }

    @Test
    fun `without an account nothing is asked, not even after removing somebody`() = runTest {
        circle.remove("a".repeat(22))

        assertEquals(emptyList<String>(), backend.calls)
    }

    @Test
    fun `leaving erases the server, the keys and the copies, but not the training`() = runTest {
        account.join("Dani")
        account.save(SocialPrivacy(hideLocation = false, sharePhotos = true))
        circle.sync()
        val id = train()

        account.leave()

        assertEquals("DELETE /v1/me", backend.calls.last())
        assertNull(account.account.first())
        assertNull(dao.get("friends"))
        assertNull(preferences.sealedSeed())
        assertEquals("the next account starts private", SocialPrivacy(), account.privacy.first())
        assertNotNull(workouts.finishedSession(id))
        assertTrue(cipher.isKeyLost)
    }

    @Test
    fun `leaving needs the server, so nothing is left behind`() = runTest {
        account.join("Dani")
        backend.answers["DELETE /v1/me"] = { error(500, "internal") }

        assertEquals(SocialError.UNAVAILABLE, failureOf { account.leave() })

        assertNotNull(account.account.first())
    }

    @Test
    fun `a lost key is reported, and the recovery key brings the same identity back`() = runTest {
        account.join("Dani")
        val before = account.account.first()!!
        val written = account.recoveryKey().text
        cipher.isKeyLost = true
        assertEquals(SocialError.IDENTITY_LOST, failureOf { account.recoveryKey() })
        account.leave()
        cipher.isKeyLost = false

        account.restore(RecoveryKey.parse(written)!!, "Otro")

        assertEquals(before, account.account.first())
    }

    private val seed = ByteArray(32) { 7 }

    /** What v0.3 left on the phone: the same seed, without a word about how it signs. */
    private suspend fun openedWithFirstVersion(): ClassicIdentity {
        val old = ClassicIdentity(seed)
        preferences.open(SocialAccount(old.id, "Dani", FriendCode("IRON-7K9P")), SocialPrivacy(), cipher.encrypt(seed))
        dataStore.edit { it.remove(booleanPreferencesKey("social_hybrid")) }
        backend.answers[REGISTER] = { json("""{"id":"${old.id}","friendCode":"IRON-7K9P","name":"Dani","privacy":$PRIVATE}""") }
        return old
    }

    /** As after opening the app again. */
    private fun reopened() = IdentityVault(preferences, cipher)

    private fun userOf(request: RecordedRequest) = request.headers["Authorization"]!!.removePrefix("IronTier ").substringBefore('.')

    @Test
    fun `new accounts are hybrid from the start and hand nothing over`() = runTest {
        account.join("Dani")

        assertEquals("ed25519+mldsa44", backend.requests.single().headers["X-Auth-Alg"])
        assertFalse("previous" in backend.bodyOf(REGISTER))
        assertTrue(reopened().identity() is HybridIdentity)
    }

    @Test
    fun `an account of the first version changes its key with the next sync and keeps its id`() = runTest {
        val old = openedWithFirstVersion()

        circle.sync()
        circle.sync()

        assertEquals("only once, and before anything else", listOf(0), backend.calls.indices.filter { backend.calls[it] == REGISTER })
        assertTrue(backend.requests.all { it.headers["X-Auth-Alg"] == "ed25519+mldsa44" })
        val body = backend.bodyOf(REGISTER)
        assertTrue(body, "\"previous\":{\"publicKey\":\"${old.publicKey}\"" in body)
        assertFalse("without a name nothing can be created", "\"name\"" in body)
        assertEquals("the friends know this one", old.id, userOf(backend.requests.last()))
        assertEquals("the key on paper still works", RecoveryKey(seed).text, reopened().key().text)
        assertEquals(old.id, reopened().identity().id)
        assertTrue(reopened().identity() is HybridIdentity)
    }

    @Test
    fun `without connection the old key waits, and nothing is lost`() = runTest {
        openedWithFirstVersion()
        val answer = backend.answers.getValue(REGISTER)
        backend.answers[REGISTER] = { error(503, "unavailable") }

        assertEquals(SocialError.UNAVAILABLE, failureOf { circle.sync() })
        assertTrue(reopened().identity() is ClassicIdentity)
        assertEquals("nothing else leaves", listOf(REGISTER), backend.calls)

        backend.answers[REGISTER] = answer
        circle.sync()
        assertTrue(reopened().identity() is HybridIdentity)
    }

    @Test
    fun `a server that refuses the new key does not leave the user without friends`() = runTest {
        val old = openedWithFirstVersion()
        backend.answers[REGISTER] = { error(400, "invalid_request") }

        circle.sync()

        assertTrue(FEED in backend.calls)
        assertEquals(old.id, userOf(backend.requests.last()))
        assertNull(backend.requests.last().headers["X-Auth-Alg"])
    }

    @Test
    fun `leaving works although the phone did not hear that its key was accepted`() = runTest {
        openedWithFirstVersion()
        backend.answers["DELETE /v1/me"] = {
            if (it.headers["X-Auth-Alg"] == null) error(401, "identity_upgraded") else json("", 204)
        }

        account.leave()

        assertNull(account.account.first())
    }

    @Test
    fun `a key written down with the first version restores its account`() = runTest {
        val old = ClassicIdentity(seed)
        backend.answers[REGISTER] = { json("""{"id":"${old.id}","friendCode":"IRON-7K9P","name":"Dani","privacy":$PRIVATE}""") }

        account.restore(RecoveryKey(seed), "Dani")
        circle.sync()

        val body = backend.bodyOf(REGISTER)
        assertTrue(body, "\"previous\":{\"publicKey\":\"${old.publicKey}\"" in body)
        assertTrue("an unknown key opens a new account, as before", "\"name\":\"Dani\"" in body)
        assertEquals(old.id, account.account.first()?.id)
        assertEquals(old.id, userOf(backend.requests.last()))
    }

    @Test
    fun `restoring keeps the privacy of the account instead of imposing the one of a new phone`() = runTest {
        backend.answers[REGISTER] = {
            json(
                """{"id":"me","friendCode":"IRON-7K9P","name":"Dani",
                "privacy":{"hideBodyWeight":false,"hideLocation":false,"sharePhotos":true,"invisible":true}}""",
            )
        }

        account.restore(RecoveryKey(ByteArray(32) { 3 }), "Otro")
        circle.sync()

        assertEquals(
            SocialPrivacy(hideBodyWeight = false, hideLocation = false, sharePhotos = true, invisible = true),
            account.privacy.first(),
        )
        assertFalse(SETTINGS in backend.calls)
        assertEquals("Dani", account.account.first()?.name)
    }

    private fun friends(calves: Double) = """{"friends":[{"id":"${"a".repeat(22)}","name":"Ana","friendCode":"IRON-ABCD","summary":{
        "globalScore":0.6,"muscleScores":{"CHEST":0.6,"LATS":0.6,"CALVES":$calves,"NECK":1},"weeklySets":{"CHEST":4},
        "weekStart":"2026-12-28","streak":{"weeks":2,"days":1,"target":3},"bodyWeightKg":null,
        "records":[{"exerciseId":"bench_press","score":0.6,"achievedAt":5}],"updatedAt":9}}],"incoming":[],"outgoing":[]}"""

    private companion object {
        val FEED_JSON = """{"sessions":[{"userId":"${"a".repeat(22)}","name":"Ana","id":77,"title":"Pierna","completedAt":5,
            "durationSeconds":60,"sets":1,"volumeKg":500.5,"records":0,"gymVerified":true,"location":null,"hasPhoto":true}]}"""
    }
}
