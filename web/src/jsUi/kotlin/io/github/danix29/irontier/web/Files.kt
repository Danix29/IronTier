package io.github.danix29.irontier.web

import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.await
import kotlin.js.Promise

private const val MAX_BACKUP_BYTES = 64.0 * 1024 * 1024

/** Gives a file to the user: with the share sheet on phones, where there is no visible downloads folder, or as a download. */
internal fun saveFile(name: String, type: String, content: String) {
    val file = js("new File([content], name, { type: type })")
    val data = js("({ files: [file] })")
    val navigator = window.navigator.asDynamic()
    val canShare = window.matchMedia("(pointer: coarse)").matches && navigator.canShare != undefined && navigator.canShare(data) as Boolean
    if (!canShare) return download(file, name)
    navigator.share(data).catch { error: dynamic -> if (error.name != "AbortError") download(file, name) }
}

private fun download(file: dynamic, name: String) {
    val url = js("URL.createObjectURL(file)")
    val link = document.createElement("a").asDynamic()
    link.href = url
    link.download = name
    link.click()
    window.setTimeout({ js("URL.revokeObjectURL(url)") }, 60_000)
}

/** Null if the browser could not read it, or if it is too long to be a backup. */
internal suspend fun readText(file: dynamic): String? = try {
    if (file.size as Double > MAX_BACKUP_BYTES) null else file.text().unsafeCast<Promise<String>>().await()
} catch (error: Throwable) {
    console.warn("file not read", error)
    null
}
