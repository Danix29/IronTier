package io.github.danix29.irontier.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.body.RankUpMoment
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.session.RecordStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "es-w384dp-h823dp-xxhdpi")
class MomentsTest {
    @get:Rule
    val compose = createComposeRule()

    private val shake = Animatable(0f)
    private var isShown by mutableStateOf(true)
    private val rises = listOf(
        RankUp(MuscleGroup.CHEST, Tier.PLATINUM, Tier.DIAMOND),
        RankUp(MuscleGroup.CORE, Tier.UNRANKED, Tier.BRONZE),
    )

    @Test
    fun `the first touch jumps to the end of the rank up and the second one closes it`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { if (isShown) RankUpMoment(rises) { isShown = false } }
        compose.mainClock.advanceTimeBy(600)
        val text = compose.onNodeWithText("Pecho sube de Platino a Diamante")

        text.performClick()
        compose.mainClock.advanceTimeBy(200)
        assertTrue(isShown)
        text.assertIsDisplayed()
        compose.onNodeWithText("Core a Bronce").assertIsDisplayed()

        text.performClick()
        compose.mainClock.advanceTimeBy(200)
        assertFalse(isShown)
    }

    @Test
    fun `without animations the rank up is a still picture`() {
        compose.setContent { CompositionLocalProvider(LocalCalm provides true) { if (isShown) RankUpMoment(rises) { isShown = false } } }

        compose.onNodeWithText("Pecho sube de Platino a Diamante").assertIsDisplayed().performClick()

        assertFalse(isShown)
    }

    private fun showRecord(isCalm: Boolean): () -> Int {
        var touches by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalCalm provides isCalm) {
                ChalkLayer(Modifier.fillMaxSize()) {
                    Box(Modifier.align(Alignment.Center)) { MainButton("Debajo", { touches++ }) }
                    if (isShown) {
                        RecordStamp(performedSet(1), shake, { isShown = false }, Modifier.align(Alignment.Center))
                    }
                }
            }
        }
        return { touches }
    }

    @Test
    fun `a record lets touches through and leaves by itself`() {
        val touches = showRecord(isCalm = false)
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithText("Récord", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Debajo").performClick()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(1, touches())
        assertTrue(isShown)

        compose.mainClock.advanceTimeBy(1500)
        assertFalse(isShown)
    }

    @Test
    fun `without animations a record is still told, for as long`() {
        showRecord(isCalm = true)
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Récord", substring = true).assertIsDisplayed()

        compose.mainClock.advanceTimeBy(1000)
        assertFalse(isShown)
    }
}
