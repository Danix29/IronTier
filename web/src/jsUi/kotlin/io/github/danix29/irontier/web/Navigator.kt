package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.nutrition.MealSlot
import java.time.LocalDate
import kotlinx.browser.window
import kotlinx.coroutines.flow.MutableStateFlow
import org.w3c.dom.PopStateEvent

internal sealed interface Screen {
    data class Food(val date: LocalDate, val slot: MealSlot) : Screen
    data class Recipes(val date: LocalDate, val slot: MealSlot) : Screen
    data class SavedRoutine(val id: Long) : Screen
    data class RoutineEditor(val id: Long) : Screen
    data object Session : Screen
    data object Profile : Screen
    data object Marks : Screen
    data object Gym : Screen
}

internal enum class Tab(val label: Int, val icon: Icon) : Screen {
    BODY(R.string.nav_body, Icon.BODY),
    TRAIN(R.string.nav_train, Icon.TRAIN),
    NUTRITION(R.string.nav_nutrition, Icon.NUTRITION),
    SETTINGS(R.string.nav_settings, Icon.SETTINGS),
}

/**
 * The open screens, the one in view last. Each one is also an entry of the browser's history, so the gesture to go back
 * works as in any other app.
 */
internal object Navigator {
    val stack = MutableStateFlow(listOf<Screen>(Tab.BODY))

    /** How far each open screen was scrolled, to find it the same when coming back. */
    val scrolls = mutableMapOf<String, Double>()

    val place: String get() = stack.value.run { "${lastIndex} ${last()}" }

    fun start() {
        window.history.replaceState(0, "")
        window.addEventListener("popstate", { event ->
            val depth = (event as PopStateEvent).state as? Int ?: 0
            if (depth < stack.value.lastIndex) stack.value = stack.value.take(depth + 1)
        })
    }

    fun open(screen: Screen) {
        if (stack.value.last() == screen) return
        stack.value += screen
        scrolls.remove(place)
        window.history.pushState(stack.value.lastIndex, "")
    }

    fun back() = window.history.back()

    fun open(tab: Tab) {
        val depth = stack.value.lastIndex
        stack.value = listOf(tab)
        if (depth > 0) window.history.go(-depth)
    }
}
