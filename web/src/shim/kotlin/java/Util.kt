@file:Suppress("PackageDirectoryMismatch")

package java.util

private external object crypto {
    fun randomUUID(): String
}

object UUID {
    fun randomUUID(): String = crypto.randomUUID()
}
