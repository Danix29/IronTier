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
import androidx.compose.ui.test.performScrollTo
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
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.first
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
    @Inject lateinit var baselines: BaselineRepository
    @Inject lateinit var diary: DiaryRepository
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

    /** The coach works out the day in the background. */
    private fun waitForWorkout() = compose.waitUntil(TIMEOUT) {
        compose.onAllNodesWithText("min en total", substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun startSession() = compose.inBackground {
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

        waitFor("¿Qué levantas ya?")
        tap("Press de banca")
        waitFor("Peso (kg)")
        compose.onNodeWithText("Peso (kg)").performTextInput("80")
        compose.onNodeWithText("Repeticiones").performTextInput("5")
        compose.onNodeWithText("Guardar").performScrollTo().performClick()
        waitFor("80 kg × 5")
        tap("Continuar")
        waitFor("Cuerpo")
        assertEquals("bench_press", compose.inBackground { baselines.marks.first() }.single().exerciseId)
        assertEquals(78.5, compose.inBackground { profiles.profile.first() }!!.weightKg, 0.0)
    }

    @Test
    fun `starting the day of the plan leads to the check-in`() {
        compose.inBackground { profiles.save(PROFILE) }
        waitFor("Entrenar")
        tap("Entrenar")
        waitForWorkout()
        compose.onNodeWithText("Empezar ", substring = true).performClick()

        waitFor("Dar permisos")
        assertNull(compose.inBackground { workouts.activeSession.first() })
    }

    @Test
    fun `an exercise whose station is busy is changed before starting`() {
        compose.inBackground { profiles.save(PROFILE) }
        compose.inBackground { routines.save(Routine("Pecho", listOf(RoutineExercise("bench_press", 4, SetTarget(6..8, 2), 180)))) }
        waitFor("Entrenar")
        tap("Entrenar")
        tap("Mis rutinas")
        tap("Pecho")
        tap("Preparar Pecho")
        waitFor("¿Es buen momento para entrenar hoy?")
        scrollTo("Press de banca")
        tap("Press de banca")
        scrollTo("Máquina ocupada")
        tap("Técnica")
        waitFor("Errores comunes")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun `a set is logged, undone and the session finished`() {
        compose.inBackground { profiles.save(PROFILE) }
        startSession()
        tap("Sesión en curso: Torso")
        tap("Registrar serie")
        waitFor("Saltar descanso")
        assertEquals(1, setCount())
        tap("Saltar descanso")
        waitFor("Registrar serie")

        compose.onNodeWithContentDescription("Deshacer la última serie").performClick()
        compose.eventually { setCount() == 0 }

        tap("Registrar serie")
        waitFor("Saltar descanso")
        tap("Terminar")
        waitFor("¿Terminar la sesión?")
        compose.onAllNodesWithText("Terminar")[1].performClick()

        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithText(" llega a ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(" llega a ", substring = true).performClick()
        waitFor("Toca un músculo para ver su detalle.")
        compose.onNodeWithText(" llega a ", substring = true).assertDoesNotExist()
        compose.eventually { compose.inBackground { workouts.activeSession.first() } == null }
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

    private fun setCount() = compose.inBackground { workouts.setsSince(Instant.EPOCH).first().size }

    @Test
    fun `a day of the plan is copied, edited and deleted as a routine`() {
        compose.inBackground { profiles.save(PROFILE) }
        waitFor("Entrenar")
        tap("Entrenar")
        waitForWorkout()
        scrollTo("Copiar a mis rutinas")
        tap("Copiar a mis rutinas")
        compose.eventually { compose.inBackground { routines.routines.first() }.size == 1 }
        val name = compose.inBackground { routines.routines.first() }.single().name

        tap("Mis rutinas")
        tap(name)
        tap("Duplicar")
        waitFor("Copia de $name")
        tap("Editar")
        waitFor("Editar rutina")
        compose.onNodeWithText("Guardar").assertIsDisplayed().performClick()
        waitFor("Copia de $name")
        assertEquals(2, compose.inBackground { routines.routines.first() }.size)

        tap("Borrar")
        waitFor("¿Borrar $name?")
        compose.onAllNodesWithText("Borrar")[1].performClick()
        compose.eventually { compose.inBackground { routines.routines.first() }.map { it.name } == listOf("Copia de $name") }
    }

    @Test
    fun `food is searched, logged and joined by a recipe`() {
        compose.inBackground { profiles.save(PROFILE) }
        val today = LocalDate.now(ZoneId.systemDefault())
        tap("Nutrición")
        tap("Añadir comida")
        waitFor("Buscar alimento")
        compose.onNodeWithText("Buscar alimento").performTextInput("arroz coci")
        tap("Arroz blanco cocido")
        waitFor("Raciones")
        compose.onNodeWithText("Añadir").performScrollTo().performClick()
        compose.eventually { compose.inBackground { diary.entriesOn(today).first() }.map { it.foodId } == listOf("rice_cooked") }

        tap("Recetas")
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasText(" min, ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText(" min, ", substring = true))[0].performClick()
        waitFor("Registrar esta comida")
        compose.onNodeWithText("Registrar esta comida").performScrollTo().performClick()
        compose.eventually { compose.inBackground { diary.entriesOn(today).first() }.size == 2 }
    }

    @Test
    fun `nutrition and settings show their content`() {
        compose.inBackground { profiles.save(PROFILE) }
        waitFor("Nutrición")
        tap("Nutrición")
        waitFor("Proteína")
        tap("Ajustes")
        waitFor("Perfil")
        scrollTo("Compartir IronTier")
        tap("Compartir IronTier")
        compose.onNodeWithContentDescription("Código QR para instalar IronTier").assertExists()
        compose.onNodeWithText("Enviar enlace").assertIsDisplayed()
        compose.onNodeWithContentDescription("Volver").performClick()
        waitFor("Perfil")
        scrollTo("Exportar series a CSV")
        compose.onNodeWithText("Exportar series a CSV").assertIsDisplayed()
    }
}
