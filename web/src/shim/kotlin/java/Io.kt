@file:Suppress("PackageDirectoryMismatch")

package java.io

/** Only so that the interfaces of the domain that name them compile: the web app stores no photos and uses no streams. */
class File(val name: String)

abstract class InputStream

abstract class OutputStream
