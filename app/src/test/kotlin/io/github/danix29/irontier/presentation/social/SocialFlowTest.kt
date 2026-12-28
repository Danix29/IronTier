package io.github.danix29.irontier.presentation.social

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import io.github.danix29.irontier.MainActivity
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.social.FakeBackend
import io.github.danix29.irontier.data.social.FakeBackend.Companion.json
import io.github.danix29.irontier.data.social.FakeSeedCipher
import io.github.danix29.irontier.data.social.SeedCipher
import io.github.danix29.irontier.di.ApplicationScope
import io.github.danix29.irontier.di.KeystoreModule
import io.github.danix29.irontier.di.NetworkModule
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.presentation.TIMEOUT
import io.github.danix29.irontier.presentation.eventually
import io.github.danix29.irontier.presentation.inBackground
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The online mode through the real screens, against a server on this computer. */
@HiltAndroidTest
@UninstallModules(NetworkModule::class, KeystoreModule::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "es-w384dp-h823dp-xxhdpi")
class SocialFlowTest {
    private val backend = FakeBackend()

    @BindValue @JvmField
    val url: HttpUrl = backend.server.url("/")

    @BindValue @JvmField
    val client: OkHttpClient = OkHttpClient()

    @BindValue @JvmField
    @ApplicationScope
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @BindValue @JvmField
    internal val cipher: SeedCipher = FakeSeedCipher()

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var profiles: ProfileRepository
    @Inject lateinit var workouts: WorkoutRepository

    @Before
    fun setUp() {
        hilt.inject()
        backend.answers[FakeBackend.FRIENDS] = { json(FRIENDS) }
        backend.answers[FakeBackend.FEED] = { json(FEED) }
        backend.answers["GET /v1/users/$ANA/sessions/77/ghost"] = { json(GHOST) }
        compose.inBackground { profiles.save(PROFILE) }
    }

    @After
    fun close() = backend.server.close()

    private fun waitFor(text: String) = compose.waitUntil(TIMEOUT) {
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    /** Buttons are disabled while the previous request is still running. */
    private fun tap(text: String) {
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).performClick()
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))
        waitFor(text)
    }

    private fun join() {
        tap("Círculo")
        waitFor("Entrena con tu gente")
        compose.onNodeWithText("Activar modo online").assertIsNotEnabled()
        assertEquals("only the search for new versions", listOf("GET /android/version"), backend.calls.distinct())
        assertTrue("which says nothing about the user", backend.requests.all { it.headers["Authorization"] == null && it.body == null })
        compose.onNodeWithText("Cómo te verán").performTextInput("Dani")
        tap("Activar modo online")
        waitFor("Actualizado el")
    }

    @Test
    fun `joining opens the feed, the crowns and the duel with a friend`() {
        join()
        waitFor("Reto de la semana: Gemelos")
        scrollTo("Ana, Pierna")
        assertFalse(backend.calls.any { it.endsWith("/photo") })

        tap("Coronas")
        waitFor("60 puntos")

        tap("Amigos")
        tap("Ana")
        waitFor("Ganas en 0")
        tap("Comparar")
        compose.onNodeWithContentDescription("Desliza para comparar").assertExists()
    }

    @Test
    fun `a friend's session becomes the ghost of the next workout`() {
        join()
        scrollTo("Usar de fantasma")
        tap("Usar de fantasma")
        waitFor("Fantasma guardado")
        compose.inBackground { workouts.startSession(Instant.now(), null, WORKOUT) }

        tap("Sesión en curso: Torso")

        waitFor("Fantasma: Ana")
        waitFor("RIR 1, 1RM estimado de 70 kg")
    }

    @Test
    fun `an invitation needs a well formed code`() {
        join()
        tap("Añadir amigo")
        waitFor("IRON-7K9P")
        compose.onNodeWithText("Enviar solicitud").assertIsNotEnabled()

        compose.onNodeWithText("Código de tu amigo").performTextInput("iron abcd")
        tap("Enviar solicitud")

        waitFor("Solicitud enviada")
        assertEquals("""{"code":"IRON-ABCD"}""", backend.bodyOf("POST /v1/friends"))
    }

    @Test
    fun `settings change the privacy and delete the account`() {
        join()
        tap("Ajustes")
        waitFor("Perfil")
        scrollTo("Modo online y privacidad")
        tap("Modo online y privacidad")
        tap("Modo invisible")
        compose.eventually { FakeBackend.SETTINGS in backend.calls }
        assertTrue(""""invisible":true""" in backend.bodyOf(FakeBackend.SETTINGS))

        scrollTo("Borrar mi cuenta online")
        tap("Borrar mi cuenta online")
        waitFor("¿Borrar tu cuenta online?")
        compose.onAllNodesWithText("Borrar mi cuenta online")[1].performClick()

        waitFor("El modo online está apagado")
        assertTrue("DELETE /v1/me" in backend.calls)
    }

    private companion object {
        val ANA = "a".repeat(22)
        val FRIENDS = """{"friends":[{"id":"$ANA","name":"Ana","friendCode":"IRON-ABCD","summary":{"globalScore":0.6,
            "muscleScores":{"CHEST":0.6,"LATS":0.6,"CALVES":0.1},"weeklySets":{"CALVES":4},"weekStart":"2026-12-28",
            "streak":{"weeks":2,"days":1,"target":3},"bodyWeightKg":null,
            "records":[{"exerciseId":"bench_press","score":0.6,"achievedAt":5}],"updatedAt":9}}],"incoming":[],"outgoing":[]}"""
        val FEED = """{"sessions":[{"userId":"$ANA","name":"Ana","id":77,"title":"Pierna","completedAt":5,"durationSeconds":60,
            "sets":1,"volumeKg":500.5,"records":0,"gymVerified":true,"location":null,"hasPhoto":true}]}"""
        const val GHOST = """{"title":"Pierna","completedAt":5,"exercises":[{"exerciseId":"bench_press","name":"Press banca",
            "sets":[{"weightKg":60,"reps":5,"seconds":0,"rir":1,"oneRepMaxKg":70}]}]}"""
    }
}
