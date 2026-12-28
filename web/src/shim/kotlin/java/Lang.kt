@file:Suppress("PackageDirectoryMismatch")

package io.github.danix29.irontier.data.backup

/** java.lang.Math, for the files shared with the app. */
internal object Math {
    fun round(value: Double): Long = kotlin.math.floor(value + 0.5).toLong()
}
