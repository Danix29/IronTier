package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.backup.BackupCodec
import io.github.danix29.irontier.data.backup.BackupSnapshot
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Writes every change as it happens. Those that come together, as when moving a stepper, are written once. */
internal class Saver(private val graph: Graph, private val storage: Storage, private val onFailure: () -> Unit) {
    private var settings = Preferences()
    private var savedData: BackupSnapshot? = null
    private var savedPreferences: Preferences? = null

    fun start(preferences: Preferences) {
        settings = preferences
        savedData = graph.store.data.value
        savedPreferences = preferences
        uiScope.launch {
            combine(graph.store.data, graph.store.settings, graph.rest.rest) { _, settings, rest -> Preferences(settings, rest) }
                .drop(1)
                .onEach { settings = it }
                .conflate()
                .collect {
                    save()
                    delay(PAUSE_MS)
                }
        }
        document.addEventListener("visibilitychange", { if (document.asDynamic().hidden) saveNow() })
        window.addEventListener("pagehide", { saveNow() })
    }

    private fun saveNow() {
        // Not a dispatched coroutine: the page may not live until its turn.
        uiScope.launch(start = CoroutineStart.UNDISPATCHED) { save() }
    }

    private suspend fun save() {
        val data = graph.store.data.value
        val preferences = settings
        val changes = buildMap {
            if (data !== savedData) put(DATA, BackupCodec.encode(data, graph.clock.instant()))
            if (preferences != savedPreferences) put(PREFERENCES, preferences.encode())
        }
        if (changes.isEmpty()) return
        val before = savedData to savedPreferences
        savedData = data
        savedPreferences = preferences
        try {
            storage.write(changes)
        } catch (error: StorageException) {
            console.error("changes not saved", error)
            savedData = before.first
            savedPreferences = before.second
            onFailure()
        }
    }

    companion object {
        const val DATA = "data"
        const val PREFERENCES = "preferences"
        private const val PAUSE_MS = 100L
    }
}
