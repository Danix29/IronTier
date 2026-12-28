package io.github.danix29.irontier.presentation.body

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.Tier
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "es-w384dp-h823dp-xxhdpi")
class BodyMapTest {
    @get:Rule
    val compose = createComposeRule()

    private var selected by mutableStateOf<MuscleGroup?>(null)
    private var tier by mutableStateOf(Tier.BRONZE)
    private var drawn = 0

    private fun draw() {
        compose.waitForIdle()
        compose.onRoot().captureToImage()
    }

    @Test
    fun `the gems are drawn once, however many muscles are chosen`() {
        compose.setContent {
            BodyMap(BodyView.FRONT, { tier.material }, selected, { selected = it }, Modifier.width(150.dp), { _, _, _ -> drawn++ })
        }
        draw()
        val once = BodyFigure.muscles(BodyView.FRONT).size
        assertEquals(once, drawn)

        listOf(MuscleGroup.CHEST, MuscleGroup.QUADS, null).forEach {
            selected = it
            draw()
        }
        assertEquals("choosing only moves what is already drawn", once, drawn)

        tier = Tier.RUBY
        draw()
        assertEquals("a new material does need new gems", once * 2, drawn)
    }
}
