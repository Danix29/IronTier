package io.github.danix29.irontier.web

import androidx.lifecycle.ViewModel
import kotlin.reflect.KProperty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.w3c.dom.Element

@DslMarker
internal annotation class UiMarker

/** Collects the children of an element. The rest of the interface is functions on top of this, as in Compose. */
@UiMarker
internal class Ui {
    val children: dynamic = js("[]")

    fun add(node: dynamic) {
        children.push(node)
    }

    operator fun String.unaryPlus() = add(this)
}

private fun nodes(content: Ui.() -> Unit): dynamic = Ui().apply(content).children

/** Null attributes are left out. Texts go through the DOM as text, never as HTML. */
internal fun Ui.el(tag: String, classes: String? = null, vararg attributes: Pair<String, Any?>, content: Ui.() -> Unit = {}) {
    val props = js("({})")
    if (classes != null) props["class"] = classes
    attributes.forEach { (name, value) -> if (value != null) props[name] = value }
    add(h(tag, props, nodes(content)))
}

internal fun Ui.text(text: String, classes: String? = null, tag: String = "p") = el(tag, classes) { +text }

private val scopeComponent: (dynamic) -> dynamic = { props -> h(Fragment, null, nodes(props.content.unsafeCast<Ui.() -> Unit>())) }

/**
 * A part of the screen with its own state. [state], [remember], [observed] and [effect] only work directly inside one,
 * always in the same order. It starts again when [key], unique among its siblings, changes.
 */
internal fun Ui.scope(key: Any, content: Ui.() -> Unit) {
    val props = js("({})")
    props["key"] = key.toString()
    props["content"] = content
    add(h(scopeComponent, props, null))
}

internal class State<T>(private val cell: dynamic, private val redraw: (dynamic) -> Unit) {
    operator fun getValue(owner: Any?, property: KProperty<*>): T = cell.current.unsafeCast<T>()

    operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
        if (cell.current == value) return
        cell.current = value
        redraw(js("({})"))
    }
}

/** What it holds is read at once after being written, without waiting for the next drawing. */
internal fun <T> state(initial: T): State<T> = State(useRef(initial), useState(null)[1].unsafeCast<(dynamic) -> Unit>())

private val kept = mutableMapOf<String, dynamic>()

/** Like [state], but it is still there when coming back to the screen. */
internal fun <T> keptState(name: String, initial: T): State<T> {
    val cell = kept.getOrPut(name) {
        val created = js("({})")
        created.current = initial
        created
    }
    return State(cell, useState(null)[1].unsafeCast<(dynamic) -> Unit>())
}

internal fun <T> remember(vararg dependencies: Any?, create: () -> T): T =
    useMemo({ create().asDynamic() }, arrayOf(*dependencies)).unsafeCast<T>()

/** Runs after drawing whenever a dependency changes. What it returns, if anything, runs before the next time and at the end. */
internal fun effect(vararg dependencies: Any?, action: () -> (() -> Unit)?) = useEffect({ action() ?: undefined }, arrayOf(*dependencies))

internal val uiScope: CoroutineScope = MainScope()

internal fun <T> Flow<T>.observed(initial: T): T {
    var current by state(initial)
    effect(this) {
        val job = uiScope.launch { collect { current = it } }
        ({ job.cancel() })
    }
    return current
}

internal fun <T> StateFlow<T>.observed(): T = observed(value)

/** A view model that lives as long as this part of the screen. */
internal fun <T : ViewModel> model(vararg dependencies: Any?, create: () -> T): T {
    val model = remember(*dependencies) { create() }
    effect(model) { { model.clear() } }
    return model
}

/** The element of the page behind a node, for what only the browser can do with it. */
internal fun <T : Element> elementRef(): dynamic = useRef(null)
