package io.github.danix29.irontier.presentation.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-w384dp-h823dp-xxhdpi")
class TouchTest {
    @get:Rule
    val compose = createComposeRule()

    private var value by mutableIntStateOf(9)

    @Before
    fun show() = compose.setContent { Stepper("Peso", value.toString(), { value-- }, { value++ }, onEdit = { value = 50 }) }

    private val plus get() = compose.onNodeWithContentDescription("Subir Peso")

    @Test
    fun `a tap is one step, and the number is read as a whole`() {
        plus.performClick()

        assertEquals(10, value)
        compose.onNodeWithText("10").performClick()
        assertEquals(50, value)
    }

    @Test
    fun `holding goes faster and faster, and letting go stops there`() {
        compose.mainClock.autoAdvance = false
        plus.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(9, value)
        compose.mainClock.advanceTimeBy(700)
        val first = value - 9
        compose.mainClock.advanceTimeBy(1000)
        val second = value - 9 - first
        assertTrue("$first and then $second", first in 3..6 && second > first * 2)

        val held = value
        plus.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(held, value)

        plus.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(held + 1, value)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-w384dp-h823dp-xxhdpi")
class SegmentedTest {
    @get:Rule
    val compose = createComposeRule()

    private var chosen by mutableIntStateOf(1)

    @Test
    fun `the chosen option is the only one selected`() {
        compose.setContent { Segmented(listOf(1, 2, 3), chosen, { "Opción $it" }, { chosen = it }) }

        compose.onNodeWithText("Opción 3").performClick()

        assertEquals(3, chosen)
        compose.onNodeWithText("Opción 3").assertIsSelected()
    }
}
