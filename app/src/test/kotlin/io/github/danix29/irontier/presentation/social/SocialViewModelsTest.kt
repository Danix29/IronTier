package io.github.danix29.irontier.presentation.social

import io.github.danix29.irontier.R
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.social.Circle
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.Friend
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialPrivacy
import io.github.danix29.irontier.domain.social.SocialSnapshot
import io.github.danix29.irontier.domain.social.Streak
import io.github.danix29.irontier.domain.social.StrengthRecord
import io.github.danix29.irontier.domain.social.WeakPoint
import io.github.danix29.irontier.domain.social.WeeklyChallenge
import io.github.danix29.irontier.presentation.MainDispatcher
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcher::class)
class SocialViewModelsTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val social = FakeSocial()
    private val account = FakeAccount(ME)
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)

    private fun snapshot(bench: Double, chestSets: Double) = SocialSnapshot(
        globalScore = bench,
        muscleScores = mapOf(MuscleGroup.CHEST to bench),
        weeklySets = mapOf(MuscleGroup.CHEST to chestSets),
        weekStart = WEEK,
        streak = Streak(1, 0, 3),
        records = listOf(StrengthRecord("bench_press", bench, NOW)),
        bodyWeightKg = null,
    )

    private val entry = FeedEntry("ana", "Ana", 7, "Torso", NOW, 60, 3, 500.0, 0, true, null, hasPhoto = true)

    private fun <T> TestScope.collect(flow: Flow<T>): List<T> {
        val seen = mutableListOf<T>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect { seen += it } }
        return seen
    }

    private fun circle() = CircleViewModel(account, social, social, store, clock)

    @Test
    fun `without an account the circle is off and opening it does not sync`() = runTest {
        account.account.value = null
        val viewModel = circle()
        val states = collect(viewModel.state)

        viewModel.onOpened()

        assertEquals(CircleState.Off, states.last())
        assertEquals(0, social.syncs)
    }

    @Test
    fun `the state gathers crowns and the progress of the challenge`() = runTest {
        social.snapshot.value = snapshot(bench = 0.6, chestSets = 4.0)
        social.circle.value = Circle(listOf(Friend("ana", "Ana", FriendCode("IRON-ABCD"), snapshot(0.8, 9.0), NOW)))
        social.challenge.value = WeeklyChallenge(WEEK, WeakPoint(MuscleGroup.CHEST, 12))

        val state = collect(circle().state).last() as CircleState.On

        assertEquals(listOf("ana", "me"), state.crowns.single().ranking.map { it.id })
        assertEquals(listOf("ana" to 9.0, "me" to 4.0), state.challenge!!.progress.map { it.id to it.sets })
        assertTrue(state.exerciseNames.getValue("bench_press").isNotEmpty())
    }

    @Test
    fun `opening syncs only when the copy is old, and the button always does`() = runTest {
        val viewModel = circle()
        viewModel.onOpened()
        social.lastSync.value = NOW.minusSeconds(30)
        viewModel.onOpened()
        assertEquals(1, social.syncs)

        viewModel.sync()
        social.lastSync.value = NOW.minusSeconds(61)
        viewModel.onOpened()

        assertEquals(3, social.syncs)
    }

    @Test
    fun `being offline is only announced when the user asks to sync`() = runTest {
        social.failure = SocialError.OFFLINE
        val viewModel = circle()
        val messages = collect(viewModel.messages)

        viewModel.onOpened()
        assertEquals(emptyList<Int>(), messages)
        viewModel.sync()

        assertEquals(listOf(R.string.error_offline), messages)
        assertFalse(viewModel.isBusy.value)
    }

    @Test
    fun `a photo is only downloaded when opened`() = runTest {
        val viewModel = circle()
        assertTrue(viewModel.photos.value.isEmpty())

        viewModel.openPhoto(entry)

        assertArrayEquals(byteArrayOf(1), viewModel.photos.value["ana" to 7L])
    }

    @Test
    fun `a wrong recovery key is refused before asking the server`() = runTest {
        account.account.value = null
        val viewModel = circle()

        assertFalse(viewModel.restore(KEY.text.dropLast(1), "Dani"))
        assertNull(account.account.value)
        assertTrue(viewModel.restore(KEY.text.lowercase(), "Dani"))
        assertEquals("Dani", account.account.value?.name)
    }

    @Test
    fun `a privacy change without connection is kept and explained`() = runTest {
        account.failure = SocialError.OFFLINE
        val viewModel = OnlineViewModel(account)
        val messages = collect(viewModel.messages)

        viewModel.save(SocialPrivacy(invisible = true))

        assertTrue(account.privacy.value.invisible)
        assertEquals(listOf(R.string.privacy_pending), messages)
    }

    @Test
    fun `no switch is lost while the previous one travels`() = runTest {
        account.answer = CompletableDeferred()
        val viewModel = OnlineViewModel(account)
        val (first, second) = SocialPrivacy(sharePhotos = true) to SocialPrivacy(sharePhotos = true, invisible = true)

        viewModel.save(first)
        viewModel.save(second)

        assertEquals(listOf(first, second), account.saved)
    }

    @Test
    fun `the room is only connected while the app is visible`() = runTest {
        val viewModel = RoomAlertsViewModel(social, store, social)

        viewModel.pause()
        assertTrue(social.isPaused)
        viewModel.resume()

        assertFalse(social.isPaused)
    }

    @Test
    fun `the recovery key is shown on request and hidden again`() = runTest {
        val viewModel = OnlineViewModel(account)
        assertNull(viewModel.recoveryKey.value)

        viewModel.showKey()
        assertEquals(KEY.text, viewModel.recoveryKey.value)
        viewModel.hideKey()

        assertNull(viewModel.recoveryKey.value)
    }

    @Test
    fun `a partner's rest or record is shown for a moment with its signal`() = runTest {
        social.open()
        val viewModel = RoomAlertsViewModel(social, store, social)
        collect(viewModel.alert)

        social.events.emit(LiveEvent.Rest("ana", 120))
        assertEquals(RoomAlert.Rest("Ana", Duration.ofMinutes(2)), viewModel.alert.value)
        val set = LiveSet("bench_press", 80.0, 5, 1, isRecord = true)
        social.events.emit(LiveEvent.SetDone("ana", set))
        assertEquals(set, (viewModel.alert.value as RoomAlert.Record).set)

        assertEquals(listOf("rest", "record"), social.signals)
        advanceTimeBy(5_000)
        assertNull(viewModel.alert.value)
    }

    @Test
    fun `ordinary sets and strangers do not interrupt`() = runTest {
        social.open()
        val viewModel = RoomAlertsViewModel(social, store, social)

        social.events.emit(LiveEvent.SetDone("ana", LiveSet("bench_press", 80.0, 5, 1, isRecord = false)))
        social.events.emit(LiveEvent.Rest("nobody", 60))

        assertNull(viewModel.alert.value)
        assertEquals(emptyList<String>(), social.signals)
    }

    private companion object {
        val WEEK: LocalDate = LocalDate.of(2026, 12, 28)
    }
}
