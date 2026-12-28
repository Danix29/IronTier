package io.github.danix29.irontier.presentation

import androidx.compose.ui.test.junit4.ComposeTestRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

internal const val TIMEOUT = 10_000L

/**
 * Runs [action] while the main thread keeps working. Blocking it instead deadlocks when a screen is opening
 * DataStore at that moment, because DataStore needs that same thread to finish.
 */
internal fun <T> ComposeTestRule.inBackground(action: suspend () -> T): T {
    val result = CoroutineScope(Dispatchers.Default).async { action() }
    eventually { result.isCompleted }
    return runBlocking { result.await() }
}

/** Waits for something that is not on the screen, letting the main thread work meanwhile. */
internal fun ComposeTestRule.eventually(condition: () -> Boolean) = waitUntil(TIMEOUT) {
    waitForIdle()
    condition()
}
