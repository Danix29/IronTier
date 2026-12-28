package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.data.backup.BackupCodec
import io.github.danix29.irontier.data.backup.DiaryCsv
import io.github.danix29.irontier.data.backup.InvalidBackupException
import io.github.danix29.irontier.data.backup.SetCsv
import io.github.danix29.irontier.data.backup.UnsupportedBackupVersionException
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.presentation.components.label
import kotlinx.browser.window
import kotlinx.coroutines.launch
import org.w3c.dom.Element

internal fun Ui.settingsScreen(graph: Graph) = scope("settings") {
    val settings = graph.store.settings.observed(TrainingSettings())
    val save = { changed: TrainingSettings ->
        uiScope.launch { graph.store.save(changed) }
        Unit
    }
    page(t(R.string.nav_settings)) {
        linkPanel(t(R.string.profile), t(R.string.profile_detail)) { Navigator.open(Screen.Profile) }
        linkPanel(t(R.string.marks), t(R.string.marks_detail)) { Navigator.open(Screen.Marks) }
        linkPanel(t(R.string.gyms), t(R.string.gyms_detail)) { Navigator.open(Screen.Gym) }
        linkPanel(t(R.string.share_app), WebTexts.SHARE_DETAIL, ::shareApp)

        sectionTitle(t(R.string.available_equipment))
        choices(Equipment.entries, { it in settings.equipment }, { t(it.label) }) {
            save(settings.copy(equipment = if (it in settings.equipment) settings.equipment - it else settings.equipment + it))
        }

        sectionTitle(t(R.string.rest_alert))
        toggle(t(R.string.sound), t(R.string.sound_detail) + " " + WebTexts.REST_DETAIL, settings.restSound) { save(settings.copy(restSound = it)) }

        sectionTitle(t(R.string.data))
        hint(t(R.string.data_detail))
        column {
            quietButton(t(R.string.export_json)) { export(graph, "json") }
            restoreButton(graph)
            quietButton(t(R.string.export_csv)) { export(graph, "csv") }
            quietButton(t(R.string.export_diary)) { export(graph, "comidas.csv") }
        }
        hint(WebTexts.ONLY_ANDROID)
    }
}

private fun export(graph: Graph, kind: String) {
    val data = graph.store.data.value
    val now = graph.clock.instant()
    val exerciseNames = (ExerciseCatalog.exercises + data.customExercises).associate { it.id to it.name }
    val content = when (kind) {
        "json" -> BackupCodec.encode(data, now)
        "csv" -> buildString { SetCsv.write(this, data.sets.sortedBy { it.completedAt }.asSequence(), exerciseNames) }
        else -> buildString { DiaryCsv.write(this, data.foodEntries.asSequence(), data.water.asSequence()) }
    }
    saveFile("irontier-${now.atZone(graph.zone).toLocalDate()}.$kind", if (kind == "json") "application/json" else "text/csv", content)
}

/** The same file as the backups of Android, in both directions. */
internal fun Ui.restoreButton(graph: Graph) = scope("restore") {
    val input = elementRef<Element>()
    var content by state<String?>(null)
    val choose = { event: dynamic ->
        val file = event.target.files[0]
        if (file != undefined) {
            uiScope.launch {
                val text = readText(file)
                // The same file can be chosen again.
                input.current.value = ""
                when {
                    text == null -> Toast.show(t(R.string.import_failed))
                    // Nothing to lose on the first run.
                    graph.store.data.value == WebStore.EMPTY -> Toast.show(restore(graph, text))
                    else -> content = text
                }
            }
        }
    }
    // Phones often do not recognize JSON, so any type can be chosen; the content is checked when reading it.
    el("input", null, "ref" to input, "type" to "file", "hidden" to true, "onChange" to choose)
    quietButton(t(R.string.import_json)) { input.current.click() }
    content?.let { json ->
        confirmDialog(t(R.string.import_title), t(R.string.import_text), t(R.string.import_confirm), true, { content = null }) {
            Toast.show(restore(graph, json))
        }
    }
}

private fun restore(graph: Graph, json: String): String = try {
    val snapshot = BackupCodec.decode(json)
    graph.store.replace(snapshot)
    uiScope.launch { graph.rest.stop() }
    t(R.string.import_done, snapshot.sets.size)
} catch (error: UnsupportedBackupVersionException) {
    console.warn("backup refused", error)
    t(R.string.import_newer)
} catch (error: InvalidBackupException) {
    console.warn("backup refused", error)
    t(R.string.import_invalid)
}

private fun shareApp() {
    val link = window.location.origin + "/"
    val navigator = window.navigator.asDynamic()
    val text = t(R.string.share_app_message, link)
    if (navigator.share != undefined) {
        navigator.share(js("({ text: text })")).catch { error: dynamic -> console.info("not shared", error) }
    } else {
        navigator.clipboard.writeText(link).then { Toast.show(WebTexts.LINK_COPIED) }
    }
}
