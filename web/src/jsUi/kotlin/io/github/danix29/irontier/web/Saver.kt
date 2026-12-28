package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.backup.BackupCodec
import io.github.danix29.irontier.data.backup.BackupSnapshot
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Writes every change at once: WebKit drops what is written while the page closes, so nothing can be left for later.
 * The changes that arrive during a write go together in the next one.
 */
internal class Saver(private val graph: Graph, private val storage: Storage, private val onFailure: () -> Unit) {
    private var savedData: BackupSnapshot? = null
    private var savedPreferences: Preferences? = null

    fun start(preferences: Preferences) {
        savedData = graph.store.data.value
        savedPreferences = preferences
        uiScope.launch {
            combine(graph.store.data, graph.store.settings, graph.rest.rest, graph.store.ranks) { _, _, _, _ -> }
                .drop(1)
                .conflate()
                .collect { save() }
        }
        document.addEventListener("visibilitychange", { if (document.asDynamic().hidden) saveNow() })
        window.addEventListener("pagehide", { saveNow() })
    }

    private fun saveNow() {
        // Not a dispatched coroutine: the page may not live until its turn.
        uiScope.launch(start = CoroutineStart.UNDISPATCHED) { save() }
    }

    /** Two may overlap when the page closes. The browser writes them in order, and each one counts on its own success. */
    private suspend fun save() {
        val data = graph.store.data.value
        val preferences = Preferences(graph.store.settings.value, graph.rest.rest.value, graph.store.ranks.value)
        val before = savedData to savedPreferences
        try {
            val changes = buildMap {
                if (data !== before.first) put(DATA, BackupCodec.encode(data, graph.clock.instant()))
                if (preferences != before.second) put(PREFERENCES, preferences.encode())
            }
            if (changes.isEmpty()) return
            savedData = data
            savedPreferences = preferences
            storage.write(changes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) { // Whatever it is, the next changes must still be saved.
            console.error("changes not saved", error)
            if (savedData === data) savedData = before.first
            if (savedPreferences === preferences) savedPreferences = before.second
            onFailure()
        }
    }

    companion object {
        const val DATA = "data"
        const val PREFERENCES = "preferences"
    }
}
