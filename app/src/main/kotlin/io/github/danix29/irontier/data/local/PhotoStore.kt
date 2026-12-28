package io.github.danix29.irontier.data.local

import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID

/** Check-in photos in private storage. No other app can see them. */
internal class PhotoStore(private val folder: File) {
    fun file(name: String) = File(folder, name)

    /** Returns the file name. Writes to a temporary file first, so a crash never leaves half a photo. */
    fun save(photo: ByteArray, capturedAt: Instant): String {
        folder.mkdirs()
        val name = "checkin_${capturedAt.toEpochMilli()}_${UUID.randomUUID().toString().take(8)}.webp"
        val temporary = file("$name.tmp")
        try {
            temporary.writeBytes(photo)
            if (!temporary.renameTo(file(name))) throw IOException("photo could not be renamed")
        } finally {
            temporary.delete()
        }
        return name
    }

    fun names(): Set<String> = folder.list().orEmpty().toSet()

    fun delete(name: String) {
        file(name).delete()
    }
}
