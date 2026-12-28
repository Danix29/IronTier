@file:Suppress("PackageDirectoryMismatch")

package androidx.compose.ui.res

import io.github.danix29.irontier.PLURALS
import io.github.danix29.irontier.TEXTS

fun stringResource(id: Int, vararg args: Any): String = TEXTS[id].filled(args)

fun pluralStringResource(id: Int, count: Int, vararg args: Any): String =
    PLURALS[id].let { (one, many) -> if (count == 1) one else many }.filled(args)

private val PLACEHOLDER = Regex("%(?:(\\d)\\$[sd]|%)")

/** Only the placeholders used in strings.xml: numbered texts and whole numbers, and the percent sign. */
private fun String.filled(args: Array<out Any>): String {
    // Android leaves the text as it is when there is nothing to fill in.
    if (args.isEmpty()) return this
    return PLACEHOLDER.replace(this) { match -> match.groupValues[1].toIntOrNull()?.let { args[it - 1].toString() } ?: "%" }
}
