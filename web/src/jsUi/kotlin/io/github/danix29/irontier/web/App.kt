package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.data.backup.BackupCodec
import io.github.danix29.irontier.data.backup.InvalidBackupException
import io.github.danix29.irontier.data.backup.UnsupportedBackupVersionException
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.theme.color
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.js.Promise
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.w3c.dom.Element

/** Short messages that leave by themselves. */
internal object Toast {
    val text = MutableStateFlow<String?>(null)
    private var timer = 0

    fun show(message: String) {
        window.clearTimeout(timer)
        text.value = message
        timer = window.setTimeout({ text.value = null }, 5000)
    }
}

internal object App {
    private val clock = Clock.systemUTC()
    private val zone = ZoneId.systemDefault()

    suspend fun start() {
        registerServiceWorker()
        Rock.start()
        waitForTurn()
        val storage: Storage
        val saved: String?
        val preferences: Preferences
        try {
            storage = Storage.open()
            saved = storage.read(Saver.DATA)
            preferences = Preferences.decode(storage.read(Saver.PREFERENCES))
        } catch (error: StorageException) {
            console.error("no storage", error)
            return show { message(WebTexts.STORAGE_BLOCKED) }
        }
        val snapshot = try {
            saved?.let(BackupCodec::decode) ?: WebStore.EMPTY
        } catch (error: UnsupportedBackupVersionException) {
            console.error("stored data not read", error)
            return show { broken(WebTexts.BROKEN_NEWER, saved.orEmpty(), storage) }
        } catch (error: InvalidBackupException) {
            // Never written over: whatever it holds may be the only copy.
            console.error("stored data not read", error)
            return show { broken(WebTexts.BROKEN_TEXT, saved.orEmpty(), storage) }
        }
        val graph = Graph(WebStore(snapshot, preferences.settings, preferences.ranks), WebRestTimer(clock, preferences.rest), clock, zone)
        Saver(graph, storage) { Toast.show(WebTexts.NOT_SAVED) }.start(preferences)
        RestAlert.start(graph)
        reloadOnNewDays(graph)
        Navigator.start()
        uiScope.launch { graph.store.ranks.collect { ranks -> ranks?.global?.takeIf { it != Tier.UNRANKED }?.let { Rock.tint(it.color) } } }
        show { root(graph) }
    }

    private fun show(content: Ui.() -> Unit) {
        val ui = Ui()
        ui.scope("app", content)
        render(ui.children, document.getElementById("app")!!)
    }

    private fun registerServiceWorker() {
        val workers = window.navigator.asDynamic().serviceWorker ?: return
        workers.register("sw.js").catch { error: dynamic -> console.warn("without offline mode", error) }
    }

    /** Two open copies would write over each other, so the second one waits until the first is closed. */
    private suspend fun waitForTurn() {
        val locks = window.navigator.asDynamic().locks ?: return
        val isMine = CompletableDeferred<Unit>()
        val notice = window.setTimeout({ show { message(WebTexts.ELSEWHERE) } }, 700)
        val lock = locks.request("irontier") {
            isMine.complete(Unit)
            Promise<Unit> { _, _ -> } // Never settled: the lock is kept until the page closes.
        }
        lock.catch { error: dynamic ->
            console.warn("no lock", error)
            isMine.complete(Unit)
        }
        isMine.await()
        window.clearTimeout(notice)
    }

    /** Installed apps stay in memory for days, and "today" is worked out when a screen opens. */
    private fun reloadOnNewDays(graph: Graph) {
        fun today(): LocalDate = clock.instant().atZone(zone).toLocalDate()
        val start = today()
        document.addEventListener("visibilitychange", {
            val isTraining = graph.store.data.value.sessions.any { it.endedAt == null }
            if (!(document.asDynamic().hidden as Boolean) && today() != start && !isTraining) window.location.reload()
        })
    }
}

private fun Ui.message(text: String) = el("section", "page message") { text(text) }

private fun Ui.broken(text: String, saved: String, storage: Storage) {
    var isResetting by state(false)
    page(
        WebTexts.BROKEN_TITLE,
        actions = {
            quietButton(WebTexts.BROKEN_RESET, isDestructive = true) { isResetting = true }
            mainButton(WebTexts.BROKEN_EXPORT) { saveFile("irontier-datos.json", "application/json", saved) }
        },
    ) { text(text) }
    if (isResetting) {
        confirmDialog(WebTexts.BROKEN_RESET_TITLE, WebTexts.BROKEN_RESET_TEXT, t(R.string.delete), true, { isResetting = false }) {
            uiScope.launch {
                storage.write(mapOf(Saver.DATA to null))
                window.location.reload()
            }
        }
    }
}

private enum class FirstRun { INSTALL, PROFILE, MARKS, DONE }

private fun Ui.root(graph: Graph) {
    // Only iPhones tell whether they were opened from the home screen, and there an installed app has its own storage.
    var step by state(
        when {
            graph.store.data.value.profile != null -> FirstRun.DONE
            window.navigator.asDynamic().standalone == false -> FirstRun.INSTALL
            else -> FirstRun.PROFILE
        },
    )
    // A restored backup already brings the profile.
    val hasProfile = remember(graph) { graph.store.profile }.observed(graph.store.data.value.profile) != null
    val toast = Toast.text.observed()
    when {
        step == FirstRun.INSTALL -> installScreen { step = FirstRun.PROFILE }
        step == FirstRun.MARKS -> marksScreen(graph, null) { step = FirstRun.DONE }
        !hasProfile -> profileScreen(graph, null) { step = FirstRun.MARKS }
        else -> mainScreens(graph)
    }
    if (toast != null) el("div", "toast", "role" to "status") { +toast }
}

private fun Ui.installScreen(onSkip: () -> Unit) = scope("install") {
    page(WebTexts.INSTALL_TITLE, actions = { quietButton(WebTexts.INSTALL_SKIP, onClick = onSkip) }) {
        text(WebTexts.INSTALL_WHY)
        el("ol", "steps") { WebTexts.INSTALL_STEPS.forEach { text(it, tag = "li") } }
    }
}

private const val SLIDE_MILLIS = 260

/** Where the new screen comes from: 1 is the right. Going back has the gesture of the phone, which already moves it. */
private fun sideOf(before: List<Screen>, now: List<Screen>): Int {
    val from = before.last()
    val to = now.last()
    return when {
        now.size > before.size -> 1
        now.size == 1 && before.size == 1 && from is Tab && to is Tab -> to.compareTo(from)
        else -> 0
    }.coerceIn(-1, 1)
}

private fun Ui.mainScreens(graph: Graph) = scope("main") {
    val stack = Navigator.stack.observed()
    val session = remember(graph) { graph.store.activeSession }.observed(null)
    // Kept while moving between tabs, so coming back does not prepare everything again.
    val train = model { graph.train() }
    val workout = model { graph.workout() }
    val nutrition = model { graph.nutrition() }
    val back = Navigator::back
    val frame = elementRef<Element>()
    val before = useRef(stack)
    useLayoutEffect({
        val side = sideOf(before.current.unsafeCast<List<Screen>>(), stack)
        before.current = stack
        if (side != 0) frame.current.unsafeCast<Element>().play(SLIDE_MILLIS, mapOf("translate" to "${20 * side}% 0", "opacity" to 0), mapOf("translate" to "0 0", "opacity" to 1))
        undefined
    }, arrayOf(stack))
    el("div", "screen", "ref" to frame) {
        when (val screen = stack.last()) {
            Tab.BODY -> bodyScreen(graph)
            Tab.TRAIN -> trainScreen(graph, train, workout)
            Tab.NUTRITION -> nutritionScreen(nutrition)
            Tab.SETTINGS -> settingsScreen(graph)
            is Screen.Food -> foodScreen(graph, screen)
            is Screen.Recipes -> recipesScreen(graph, screen)
            is Screen.SavedRoutine -> savedRoutineScreen(graph, screen.id)
            is Screen.RoutineEditor -> routineEditor(graph, screen.id)
            Screen.Session -> sessionScreen(graph)
            Screen.Profile -> profileScreen(graph, back, back)
            Screen.Marks -> marksScreen(graph, back)
            Screen.Gym -> gymScreen(graph)
        }
    }
    if (stack.size > 1) return@scope
    if (session != null) {
        val title = session.title.ifEmpty { t(R.string.free_workout) }
        el("button", "banner", "type" to "button", "onClick" to { Navigator.open(Screen.Session) }) { +t(R.string.session_in_progress, title) }
    }
    el("nav", "tabs") {
        Tab.entries.forEach { tab ->
            val current = if (tab == stack.last()) "page" else null
            el("button", null, "type" to "button", "aria-current" to current, "onClick" to { Navigator.open(tab) }) {
                icon(tab.icon)
                text(t(tab.label), tag = "span")
            }
        }
    }
}
