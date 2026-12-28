@file:Suppress("PackageDirectoryMismatch")

package androidx.compose.ui.graphics

data class Color(val value: Long) {
    /** As CSS expects it. */
    val css: String get() = "#" + (value and 0xFFFFFF).toString(16).padStart(6, '0')

    val rgb: Int get() = (value and 0xFFFFFF).toInt()
}

fun lerp(start: Color, stop: Color, fraction: Float): Color {
    var mixed = 0xFFL
    for (shift in listOf(16, 8, 0)) {
        val from = (start.value shr shift) and 0xFF
        val to = (stop.value shr shift) and 0xFF
        mixed = (mixed shl 8) or (from + (to - from) * fraction).toLong()
    }
    return Color(mixed)
}
