@file:Suppress("PackageDirectoryMismatch")

package androidx.annotation

/** Stand-ins for the few names of Android that the files reused from the app mention. */
@Target(AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.PROPERTY)
annotation class StringRes
