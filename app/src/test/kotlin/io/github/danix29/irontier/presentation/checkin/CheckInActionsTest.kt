package io.github.danix29.irontier.presentation.checkin

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.PHOTO
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A gym saved by mistake blocks every later check-in, so it always takes a deliberate tap. */
@RunWith(RobolectricTestRunner::class)
class CheckInActionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val started = mutableListOf<Boolean>()

    private fun show(distanceMeters: Double?) = compose.setContent {
        CheckInActions(CheckInState.Verified(PHOTO, FIX, distanceMeters), {}, { started += it }, {})
    }

    @Test
    fun `the first check-in does not save the gym by default`() {
        show(distanceMeters = null)
        compose.onNodeWithText("Empezar").performClick()

        assertEquals(listOf(false), started)
    }

    @Test
    fun `the gym is saved when the user asks for it`() {
        show(distanceMeters = null)
        compose.onNodeWithText("Guardar como mi gimnasio").performClick()
        compose.onNodeWithText("Empezar").performClick()

        assertEquals(listOf(true), started)
    }

    @Test
    fun `a gym already saved is not replaced`() {
        show(distanceMeters = 12.0)
        compose.onNodeWithText("Empezar").performClick()

        assertEquals(listOf(false), started)
    }
}
