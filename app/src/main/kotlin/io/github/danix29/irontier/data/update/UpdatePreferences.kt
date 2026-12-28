package io.github.danix29.irontier.data.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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

    /** Version that Android refused to install. */
    suspend fun rejected(): Int? = preferences.first()[REJECTED]

    suspend fun reject(versionCode: Int) {
        dataStore.edit { it[REJECTED] = versionCode }
    }

    private companion object {
        val AUTOMATIC = booleanPreferencesKey("update_automatic")
        val LAST_CHECK = longPreferencesKey("update_last_check")
        val REJECTED = intPreferencesKey("update_rejected")
    }
}
