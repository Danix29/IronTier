package io.github.danix29.irontier.presentation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.danix29.irontier.MainActivity
import io.github.danix29.irontier.R
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.PHOTO
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the real activity over the production graph, database included, on the size of a tall phone. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "es-w384dp-h823dp-xxhdpi")
class AppFlowTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var profiles: ProfileRepository
    @Inject lateinit var checkIns: CheckInRepository
    @Inject lateinit var workouts: WorkoutRepository
    @Inject lateinit var routines: RoutineRepository

    @Before
    fun inject() = hilt.inject()

    private fun waitFor(text: String) = compose.waitUntil(TIMEOUT) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
    }

    private fun startSession() = runBlocking {
        workouts.startSession(Instant.now(), checkIns.add(FIX, PHOTO), WORKOUT)
    }

    @Test
    fun `the first run asks for the profile and then opens the app`() {
        waitFor("Tus datos")
        compose.onNodeWithText("Guardar").assertIsNotEnabled()
        tap("Hombre")
        compose.onNodeWithText("Día").performTextInput("5")
        compose.onNodeWithText("Mes").performTextInput("6")
        compose.onNodeWithText("Año").performTextInput("2000")
        compose.onNodeWithText("Peso (kg)").performTextInput("78,5")
        compose.onNodeWithText("Altura (cm)").performTextInput("180")
        compose.onNodeWithText("Guardar").assertIsEnabled().performClick()

        waitFor("Sin rango")
        assertEquals(78.5, runBlocking { profiles.profile.first() }!!.weightKg, 0.0)
    }

    @Test
    fun `starting the day of the plan leads to the check-in`() {
        runBlocking { profiles.save(PROFILE) }
        waitFor("Entrenar")
        tap("Entrenar")
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithText("Empezar ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Empezar ", substring = true).performClick()

        waitFor("Dar permisos")
        assertNull(runBlocking { workouts.activeSession.first() })
    }

    @Test
    fun `a set is logged, undone and the session finished`() {
        runBlocking { profiles.save(PROFILE) }
        startSession()
        tap("Sesión en curso: Torso")
        tap("Registrar serie")
        waitFor("Saltar descanso")
        assertEquals(1, setCount())
        tap("Saltar descanso")
        waitFor("Registrar serie")

        compose.onNodeWithContentDescription("Deshacer la última serie").performClick()
        compose.waitUntil(TIMEOUT) { setCount() == 0 }

        tap("Registrar serie")
        waitFor("Saltar descanso")
        tap("Terminar")
        waitFor("¿Terminar la sesión?")
        compose.onAllNodesWithText("Terminar")[1].performClick()

        waitFor("Cuerpo")
        compose.waitUntil(TIMEOUT) { runBlocking { workouts.activeSession.first() } == null }
        assertEquals(1, setCount())
    }

    @Test
    fun `opening the app clears the rest notification`() {
        val notifications = compose.activity.getSystemService<NotificationManager>()!!
        notifications.createNotificationChannel(NotificationChannel("test", "test", NotificationManager.IMPORTANCE_LOW))
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        val notification = Notification.Builder(compose.activity, "test").setSmallIcon(R.drawable.ic_notification).build()
        notifications.notify(1, notification)
        assertEquals(1, notifications.activeNotifications.size)

        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        assertEquals(0, notifications.activeNotifications.size)
    }

    private fun setCount() = runBlocking { workouts.setsSince(Instant.EPOCH).first().size }

    @Test
    fun `a day of the plan is copied, edited and deleted as a routine`() {
        runBlocking { profiles.save(PROFILE) }
        waitFor("Entrenar")
        tap("Entrenar")
        waitFor("Mis rutinas")
        scrollTo("Copiar a mis rutinas")
        tap("Copiar a mis rutinas")
        compose.waitUntil(TIMEOUT) { runBlocking { routines.routines.first() }.size == 1 }
        val name = runBlocking { routines.routines.first() }.single().name

        tap("Mis rutinas")
        tap(name)
        tap("Duplicar")
        waitFor("Copia de $name")
        tap("Editar")
        waitFor("Editar rutina")
        compose.onNodeWithText("Guardar").assertIsDisplayed().performClick()
        waitFor("Copia de $name")
        assertEquals(2, runBlocking { routines.routines.first() }.size)

        tap("Borrar")
        waitFor("¿Borrar $name?")
        compose.onAllNodesWithText("Borrar")[1].performClick()
        compose.waitUntil(TIMEOUT) { runBlocking { routines.routines.first() }.map { it.name } == listOf("Copia de $name") }
    }

    @Test
    fun `nutrition and settings show their content`() {
        runBlocking { profiles.save(PROFILE) }
        waitFor("Nutrición")
        tap("Nutrición")
        waitFor("Proteína")
        tap("Ajustes")
        waitFor("Perfil")
        scrollTo("Exportar series a CSV")
        compose.onNodeWithText("Exportar series a CSV").assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
