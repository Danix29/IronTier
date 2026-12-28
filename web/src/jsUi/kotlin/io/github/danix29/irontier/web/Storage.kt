package io.github.danix29.irontier.web

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.browser.window
import kotlinx.coroutines.suspendCancellableCoroutine

internal class StorageException(message: String) : Exception(message)

/** Texts by name in IndexedDB, the only storage of the browser without a small limit. */
internal class Storage private constructor(private val database: dynamic) {
    suspend fun read(key: String): String? =
        result(database.transaction(STORE).objectStore(STORE).get(key)).unsafeCast<String?>()

    /** Everything or nothing. It is already on its way when this suspends, so it also works while the page closes. */
    suspend fun write(values: Map<String, String?>) = suspendCancellableCoroutine { continuation ->
        val transaction = database.transaction(STORE, "readwrite")
        transaction.oncomplete = { continuation.resume(Unit) }
        transaction.onabort = { continuation.resumeWithException(StorageException("not written: ${transaction.error}")) }
        val store = transaction.objectStore(STORE)
        values.forEach { (key, value) -> if (value == null) store.delete(key) else store.put(value, key) }
        // Without this a page that closes now would cancel it.
        transaction.commit()
    }

    companion object {
        private const val STORE = "values"

        suspend fun open(): Storage {
            val factory = window.asDynamic().indexedDB ?: throw StorageException("no IndexedDB")
            val request = try {
                factory.open("irontier", 1)
            } catch (error: Throwable) {
                throw StorageException("refused: ${error.message}")
            }
            request.onupgradeneeded = { request.result.createObjectStore(STORE) }
            return Storage(result(request))
        }

        private suspend fun result(request: dynamic): dynamic = suspendCancellableCoroutine<Any?> { continuation ->
            request.onsuccess = { continuation.resume(request.result.unsafeCast<Any?>()) }
            request.onerror = { continuation.resumeWithException(StorageException("failed: ${request.error}")) }
        }
    }
}
