package io.github.danix29.irontier.data.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** They belong to the phone, so backups leave them out. */
internal class UpdatePreferences @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val preferences = dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val isAutomatic: Flow<Boolean> = preferences.map { it[AUTOMATIC] ?: true }.distinctUntilChanged()

    suspend fun setAutomatic(isAutomatic: Boolean) {
        dataStore.edit { it[AUTOMATIC] = isAutomatic }
    }

    suspend fun lastCheck(): Instant? = preferences.first()[LAST_CHECK]?.let(Instant::ofEpochMilli)

    suspend fun checked(at: Instant) {
        dataStore.edit { it[LAST_CHECK] = at.toEpochMilli() }
    }

    /** When it last failed, for example without connection. */
    suspend fun lastFailure(): Instant? = preferences.first()[LAST_FAILURE]?.let(Instant::ofEpochMilli)

    suspend fun failed(at: Instant) {
        dataStore.edit { it[LAST_FAILURE] = at.toEpochMilli() }
    }

    /** Checksum of the file that cannot be installed. Not its version, which may be published again, well made. */
    suspend fun rejected(): String? = preferences.first()[REJECTED]

    suspend fun reject(sha256: String) {
        dataStore.edit { it[REJECTED] = sha256 }
    }

    /** Checksum of the file Android wanted to ask about. */
    suspend fun confirmed(): String? = preferences.first()[CONFIRMED]

    suspend fun confirm(sha256: String) {
        dataStore.edit { it[CONFIRMED] = sha256 }
    }

    private companion object {
        val AUTOMATIC = booleanPreferencesKey("update_automatic")
        val LAST_CHECK = longPreferencesKey("update_last_check")
        val LAST_FAILURE = longPreferencesKey("update_last_failure")
        val REJECTED = stringPreferencesKey("update_rejected_file")
        val CONFIRMED = stringPreferencesKey("update_confirmed_file")
    }
}
