package io.github.danix29.irontier.web

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.browser.window
import kotlinx.coroutines.suspendCancellableCoroutine

internal class StorageException(message: String) : Exception(message)

/** Texts by name in IndexedDB, the only storage of the browser without a small limit. */
internal class Storage private constructor(private var database: dynamic) {
    suspend fun read(key: String): String? = result { database.transaction(STORE).objectStore(STORE).get(key) }.unsafeCast<String?>()

    /** Everything or nothing. It is already on its way when this suspends, so it also works while the page closes. */
    suspend fun write(values: Map<String, String?>) = try {
        attempt(values)
    } catch (error: StorageException) {
        // iOS closes the connection of an app that has been in the background, without telling it.
        console.warn("writing again", error)
        database = connect()
        attempt(values)
    }

    private suspend fun attempt(values: Map<String, String?>) = suspendCancellableCoroutine { continuation ->
        fun fail(reason: Any?) {
            if (continuation.isActive) continuation.resumeWithException(StorageException("not written: $reason"))
        }
        try {
            val transaction = database.transaction(STORE, "readwrite")
            transaction.oncomplete = { if (continuation.isActive) continuation.resume(Unit) }
            transaction.onabort = { fail(transaction.error) }
            val store = transaction.objectStore(STORE)
            values.forEach { (key, value) -> if (value == null) store.delete(key) else store.put(value, key) }
            // Without this a page that closes now would cancel it.
            transaction.commit()
        } catch (error: Throwable) {
            fail(error.message)
        }
    }

    companion object {
        private const val STORE = "values"

        suspend fun open() = Storage(connect())

        private suspend fun connect(): dynamic {
            val factory = window.asDynamic().indexedDB ?: throw StorageException("no IndexedDB")
            return result {
                val request = factory.open("irontier", 1)
                request.onupgradeneeded = { request.result.createObjectStore(STORE) }
                request
            }
        }

        private suspend fun result(ask: () -> dynamic): dynamic {
            val request = try {
                ask()
            } catch (error: Throwable) {
                throw StorageException("refused: ${error.message}")
            }
            return suspendCancellableCoroutine<Any?> { continuation ->
                request.onsuccess = { continuation.resume(request.result.unsafeCast<Any?>()) }
                request.onerror = { continuation.resumeWithException(StorageException("failed: ${request.error}")) }
            }
        }
    }
}
