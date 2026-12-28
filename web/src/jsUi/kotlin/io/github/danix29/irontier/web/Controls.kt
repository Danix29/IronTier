package io.github.danix29.irontier.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.components.toDecimalOrNull
import kotlin.math.max
import kotlinx.browser.window
import org.w3c.dom.Element

// The controls of the app (Controls.kt and Screens.kt) for the browser. Sizes and colors are in app.css.

internal fun t(id: Int, vararg args: Any): String = stringResource(id, *args)

/** The same strokes as the icons of the app. */
internal enum class Icon(val path: String) {
    BODY("M12,3 a2.2,2.2 0 1,0 0.01,0 M7,20 L9,13 L8,9.5 L16,9.5 L15,13 L17,20 M8,9.5 L5,14 M16,9.5 L19,14 M12,15 L12,16"),
    TRAIN("M9,12 L15,12 M8,6.5 L8,17.5 M16,6.5 L16,17.5 M4.5,9 L4.5,15 M19.5,9 L19.5,15"),
    NUTRITION(
        "M12,7.5 C9,5.5 5,7 5,12 C5,16.5 8,20.5 10,20.5 C11,20.5 11.3,20 12,20 C12.7,20 13,20.5 14,20.5 C16,20.5 19,16.5 19,12 " +
            "C19,7 15,5.5 12,7.5 Z M12,7.5 C12,5.5 13,4 15,3.5",
    ),
    SETTINGS("M4,7 L13,7 M18,7 L20,7 M4,17 L6,17 M11,17 L20,17 M15.5,4.5 a2.5,2.5 0 1,0 0.01,0 M8.5,14.5 a2.5,2.5 0 1,0 0.01,0"),
    BACK("M15,5 L8,12 L15,19"),
    FORWARD("M9,5 L16,12 L9,19"),
    UP("M5,15 L12,8 L19,15"),
    DOWN("M5,9 L12,16 L19,9"),
    ADD("M12,5 L12,19 M5,12 L19,12"),
    REMOVE("M5,12 L19,12"),
    CLOSE("M6,6 L18,18 M18,6 L6,18"),
    UNDO("M8,5 L4,9 L8,13 M4,9 L14,9 C17.5,9 20,11.5 20,14.5 C20,17.5 17.5,19.5 14.5,19.5 L10,19.5"),
}

internal fun Ui.icon(icon: Icon) = el("svg", "icon", "viewBox" to "0 0 24 24", "aria-hidden" to "true") { el("path", null, "d" to icon.path) }

internal fun Ui.hint(text: String, color: Color? = null) = el("p", "hint", "style" to color?.let { "color:${it.css}" }) { +text }

internal fun Ui.sectionTitle(text: String) = text(text, "section", "h2")

internal fun Ui.row(classes: String = "", content: Ui.() -> Unit) = el("div", "row $classes", content = content)

internal fun Ui.column(classes: String = "", content: Ui.() -> Unit) = el("div", "column $classes", content = content)

/** The main action of a screen. There is at most one, always near the thumb. */
internal fun Ui.mainButton(text: String, isEnabled: Boolean = true, onClick: () -> Unit) =
    el("button", "main", "type" to "button", "disabled" to !isEnabled, "onClick" to onClick) { +text }

internal fun Ui.quietButton(text: String, isEnabled: Boolean = true, isDestructive: Boolean = false, onClick: () -> Unit) =
    el("button", if (isDestructive) "quiet destructive" else "quiet", "type" to "button", "disabled" to !isEnabled, "onClick" to onClick) { +text }

internal fun Ui.iconButton(icon: Icon, label: String, isEnabled: Boolean = true, onClick: () -> Unit) =
    el("button", "plain", "type" to "button", "aria-label" to label, "disabled" to !isEnabled, "onClick" to onClick) { icon(icon) }

internal fun <T> Ui.segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
    scope("segmented ${options.joinToString { label(it) }}") {
        val group = elementRef<Element>()
        val index = options.indexOf(selected)
        val marked = useRef(index)
        useLayoutEffect({
            slideMark(group.current.children, marked.current.unsafeCast<Int>(), index)
            marked.current = index
            undefined
        }, arrayOf(index))
        el("div", "segmented", "role" to "radiogroup", "ref" to group) {
            options.forEach { option ->
                el(
                    "button", null, "type" to "button", "role" to "radio", "aria-checked" to (option == selected).toString(),
                    "onClick" to { onSelect(option) },
                ) { +label(option) }
            }
        }
    }

/** The mark belongs to the chosen button, so it starts where the previous one was and goes home. */
private fun slideMark(buttons: dynamic, from: Int, to: Int) {
    if (from == to || from < 0 || to < 0) return
    val old = buttons[from].getBoundingClientRect()
    val new = buttons[to].getBoundingClientRect()
    val start = "translateX(${old.left - new.left}px) scaleX(${old.width / new.width})"
    buttons[to].unsafeCast<Element>().play(240, mapOf("transform" to start), mapOf("transform" to "none"), pseudo = "::before")
}

internal fun Ui.choice(text: String, isSelected: Boolean, onClick: () -> Unit) =
    el("button", "choice", "type" to "button", "aria-pressed" to isSelected.toString(), "onClick" to onClick) { +text }

/** @param scrolls in one line that moves sideways instead of as many lines as needed. */
internal fun <T> Ui.choices(options: List<T>, isSelected: (T) -> Boolean, label: (T) -> String, scrolls: Boolean = false, onClick: (T) -> Unit) =
    el("div", if (scrolls) "choices strip" else "choices") { options.forEach { choice(label(it), isSelected(it)) { onClick(it) } } }

/** With [onClick] the whole panel is a button, except the controls inside. */
internal fun Ui.panel(onClick: (() -> Unit)? = null, isExpanded: Boolean? = null, isSelected: Boolean = false, content: Ui.() -> Unit) {
    val classes = if (isSelected) "panel selected" else "panel"
    if (onClick == null) return el("div", classes, content = content)
    val tap = { event: dynamic -> if (event.target.closest("button,input,a,[role=switch]") == null) onClick() }
    val press = { event: dynamic ->
        if (event.target == event.currentTarget && (event.key == "Enter" || event.key == " ")) {
            event.preventDefault()
            onClick()
        }
    }
    el(
        "div", "$classes tappable", "role" to "button", "tabIndex" to 0, "aria-expanded" to isExpanded?.toString(), "onClick" to tap,
        "onKeyDown" to press, content = content,
    )
}

internal fun Ui.linkPanel(title: String, detail: String, onClick: () -> Unit) = panel(onClick) {
    row {
        column("grow") {
            text(title, "title")
            hint(detail)
        }
        icon(Icon.FORWARD)
    }
}

/** A value between two large buttons. Tapping the value opens [onEdit] to type it. */
internal fun Ui.stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, onEdit: (() -> Unit)? = null, isLarge: Boolean = false) =
    scope("stepper $label") {
        val shown = elementRef<Element>()
        val before = useRef(value)
        useLayoutEffect({
            val grows = (value.toDecimalOrNull() ?: 0.0) >= (before.current.unsafeCast<String>().toDecimalOrNull() ?: 0.0)
            if (value != before.current) shown.current.unsafeCast<Element>().play(190, mapOf("translate" to if (grows) "0 45%" else "0 -45%", "opacity" to 0))
            before.current = value
            undefined
        }, arrayOf(value))
        val number: Ui.() -> Unit = { el("span", null, "ref" to shown) { +value } }
        el("div", if (isLarge) "stepper large" else "stepper") {
            text(label, "label")
            row {
                roundButton(Icon.REMOVE, t(R.string.decrease, label), onMinus)
                if (onEdit == null) {
                    el("p", "value", content = number)
                } else {
                    el("button", "value", "type" to "button", "aria-label" to "$label: $value", "onClick" to onEdit, content = number)
                }
                roundButton(Icon.ADD, t(R.string.increase, label), onPlus)
            }
        }
    }

/** Held down, it does the same again and again, faster and faster. */
private class Hold {
    var action = {}
    private var timer = 0
    private var hasRepeated = false

    fun press() {
        release()
        hasRepeated = false
        timer = window.setTimeout({ repeatAfter(SLOWEST_MILLIS) }, HOLD_MILLIS)
    }

    private fun repeatAfter(pause: Double) {
        hasRepeated = true
        action()
        timer = window.setTimeout({ repeatAfter(max(FASTEST_MILLIS, pause * ACCELERATION)) }, pause.toInt())
    }

    fun release() = window.clearTimeout(timer)

    /** The release of a long press also counts as a click, unlike the keys, whose clicks have no count. */
    fun click(count: Int) {
        if (!hasRepeated || count == 0) action()
        hasRepeated = false
    }

    private companion object {
        const val HOLD_MILLIS = 400
        const val SLOWEST_MILLIS = 150.0
        const val FASTEST_MILLIS = 45.0
        const val ACCELERATION = 0.86
    }
}

private fun Ui.roundButton(icon: Icon, label: String, action: () -> Unit) = scope(label) {
    val hold = remember { Hold() }
    hold.action = action
    effect { { hold.release() } }
    val release = { hold.release() }
    el(
        "button", "round", "type" to "button", "aria-label" to label, "onPointerDown" to { hold.press() }, "onPointerUp" to release,
        "onPointerCancel" to release, "onPointerLeave" to release, "onClick" to { event: dynamic -> hold.click(event.detail as Int) },
    ) { icon(icon) }
}

internal fun Ui.meter(fraction: Double, color: Color? = null) = el("div", "meter") {
    val percent = fraction.coerceIn(0.0, 1.0) * 100
    el("div", null, "style" to "width:$percent%" + (color?.let { ";background:${it.css}" } ?: ""))
}

internal fun Ui.toggle(title: String, detail: String?, isOn: Boolean, onChange: (Boolean) -> Unit) =
    el("button", "toggle", "type" to "button", "role" to "switch", "aria-checked" to isOn.toString(), "onClick" to { onChange(!isOn) }) {
        el("span", "column grow") {
            text(title, tag = "span")
            if (detail != null) text(detail, "small", "span")
        }
        el("span", "switch")
    }

/** @param accepts what may be written; the rest is ignored as it is typed. */
internal fun Ui.textField(
    value: String,
    label: String,
    onChange: (String) -> Unit,
    mode: String = "text",
    isWrong: Boolean = false,
    onEnter: (() -> Unit)? = null,
    isFocused: Boolean = false,
    accepts: (String) -> Boolean = { true },
) = scope("field $label") {
    val input = elementRef<Element>()
    useEffect({
        if (isFocused) {
            input.current.focus()
            input.current.select()
        }
        undefined
    }, arrayOf())
    val write = { event: dynamic ->
        val text = event.target.value as String
        if (accepts(text)) onChange(text) else event.target.value = value
    }
    val press = { event: dynamic -> if (event.key == "Enter") onEnter?.invoke() ?: event.target.blur() }
    el("label", if (isWrong) "field wrong" else "field") {
        text(label, "label", "span")
        el(
            "input", null, "ref" to input, "type" to "text", "inputMode" to mode, "value" to value, "autoComplete" to "off",
            "enterKeyHint" to (if (mode == "search") "search" else "done"), "onInput" to write, "onKeyDown" to press,
        )
    }
}

/** Digits only; whoever uses it decides whether the number makes sense. */
internal fun Ui.numberField(
    value: String,
    label: Int,
    onChange: (String) -> Unit,
    maxLength: Int = 5,
    isWrong: Boolean = false,
    isDecimal: Boolean = false,
) = textField(value, t(label), onChange, if (isDecimal) "decimal" else "numeric", isWrong) { text ->
    text.length <= maxLength && text.all { it in '0'..'9' || (isDecimal && it in ".,") }
}

/** Frame of dialogs and sheets. The browser keeps the focus inside and closes it with Escape. */
private fun Ui.modal(classes: String, onDismiss: () -> Unit, content: Ui.() -> Unit) = scope(classes) {
    val dialog = elementRef<Element>()
    useLayoutEffect({
        dialog.current.showModal()
        // Not its first control, which on a phone could open the keyboard.
        dialog.current.focus()
        undefined
    }, arrayOf())
    val cancel = { event: dynamic ->
        event.preventDefault()
        onDismiss()
    }
    // The dialog itself is only touched outside its content.
    val tap = { event: dynamic -> if (event.target == dialog.current) onDismiss() }
    el("dialog", classes, "ref" to dialog, "tabIndex" to -1, "onCancel" to cancel, "onClick" to tap) { el("div", "content", content = content) }
}

/** A panel that comes up from the bottom, closed by touching outside. */
internal fun Ui.sheet(onDismiss: () -> Unit, content: Ui.() -> Unit) = modal("sheet", onDismiss, content)

internal fun Ui.confirmDialog(
    title: String,
    text: String,
    confirm: String,
    isDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) = modal("box", onDismiss) {
    text(title, "headline", "h2")
    text(text)
    dialogButtons(confirm, true, isDestructive, onDismiss) {
        onDismiss()
        onConfirm()
    }
}

private fun Ui.dialogButtons(confirm: String, isEnabled: Boolean, isDestructive: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) = row("end") {
    el("button", "plain muted", "type" to "button", "onClick" to onDismiss) { +t(R.string.cancel) }
    el(
        "button", if (isDestructive) "plain destructive" else "plain", "type" to "button", "disabled" to !isEnabled, "onClick" to onConfirm,
    ) { +confirm }
}

internal fun Ui.numberDialog(title: String, initial: String, isValid: (Double) -> Boolean, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) =
    modal("box", onDismiss) {
        var written by state(initial)
        val value = written.toDecimalOrNull()?.takeIf(isValid)
        val confirm = {
            if (value != null) {
                onDismiss()
                onConfirm(value)
            }
        }
        textField(written, title, { written = it }, "decimal", value == null, confirm, isFocused = true) { text ->
            text.length <= 7 && text.all { it in '0'..'9' || it in ".," }
        }
        dialogButtons(t(R.string.accept), value != null, false, onDismiss, confirm)
    }

internal fun Ui.textDialog(title: String, initial: String, maxLength: Int, onDismiss: () -> Unit, onConfirm: (String) -> Unit) =
    modal("box", onDismiss) {
        var written by state(initial)
        val confirm = {
            if (written.isNotBlank()) {
                onDismiss()
                onConfirm(written.trim())
            }
        }
        textField(written, title, { written = it }, onEnter = confirm, isFocused = true) { it.length <= maxLength }
        dialogButtons(t(R.string.accept), written.isNotBlank(), false, onDismiss, confirm)
    }

/** Frame of every screen: a scrolling body above and the actions fixed at the bottom, within reach of the thumb. */
internal fun Ui.page(
    title: String?,
    onBack: (() -> Unit)? = null,
    header: Ui.() -> Unit = {},
    actions: (Ui.() -> Unit)? = null,
    content: Ui.() -> Unit,
) = el("section", "page") {
    if (title != null) {
        el("header") {
            if (onBack != null) iconButton(Icon.BACK, t(R.string.back), onClick = onBack)
            text(title, null, "h1")
            header()
        }
    }
    scope("body") {
        val body = elementRef<Element>()
        val place = Navigator.place
        useLayoutEffect({
            val element = body.current
            element.scrollTop = Navigator.scrolls[place] ?: 0.0
            // The element is already gone when this part ends, so the place is written down while it moves.
            val note = { Navigator.scrolls[place] = element.scrollTop as Double }
            element.addEventListener("scroll", note, js("({ passive: true })"))
            ({ element.removeEventListener("scroll", note) })
        }, arrayOf(place))
        el("div", "body", "ref" to body, content = content)
    }
    if (actions != null) el("div", "actions", content = actions)
}

internal fun Ui.loading() = el("div", "loading")
