package io.github.danix29.irontier.data.social

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialPrivacy
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Online identity and privacy. Not part of the backups, which are plain text. */
@Singleton
internal class SocialPreferences @Inject constructor(private val dataStore: DataStore<Preferences>) {
    private val preferences: Flow<Preferences> = dataStore.data.catch { error ->
        if (error !is IOException) throw error
        Log.w("SocialPreferences", "preferences could not be read", error)
        emit(emptyPreferences())
    }

    val account: Flow<SocialAccount?> = preferences.map(::readAccount).distinctUntilChanged()

    /** Anything missing reads as the most private option. */
    val privacy: Flow<SocialPrivacy> = preferences.map {
        val default = SocialPrivacy()
        SocialPrivacy(
            hideBodyWeight = it[HIDE_BODY_WEIGHT] ?: default.hideBodyWeight,
            hideLocation = it[HIDE_LOCATION] ?: default.hideLocation,
            sharePhotos = it[SHARE_PHOTOS] ?: default.sharePhotos,
            invisible = it[INVISIBLE] ?: default.invisible,
        )
    }.distinctUntilChanged()

    val lastSync: Flow<Instant?> = preferences.map { it[LAST_SYNC]?.let(Instant::ofEpochMilli) }.distinctUntilChanged()

    suspend fun sealedSeed(): ByteArray? = preferences.first()[SEALED_SEED]

    /** Whether the server does not know the current name or privacy yet. */
    suspend fun areSettingsPending(): Boolean = preferences.first()[SETTINGS_PENDING] ?: false

    suspend fun open(account: SocialAccount, sealedSeed: ByteArray) {
        dataStore.edit {
            it[ID] = account.id
            it[NAME] = account.name
            it[CODE] = account.code.value
            it[SEALED_SEED] = sealedSeed
            it[SETTINGS_PENDING] = true
        }
    }

    suspend fun close() {
        dataStore.edit { listOf(ID, NAME, CODE, SEALED_SEED, SETTINGS_PENDING, LAST_SYNC).forEach { key -> it.remove(key) } }
    }

    suspend fun save(privacy: SocialPrivacy) {
        dataStore.edit {
            it[HIDE_BODY_WEIGHT] = privacy.hideBodyWeight
            it[HIDE_LOCATION] = privacy.hideLocation
            it[SHARE_PHOTOS] = privacy.sharePhotos
            it[INVISIBLE] = privacy.invisible
            it[SETTINGS_PENDING] = true
        }
    }

    suspend fun rename(name: String) {
        dataStore.edit {
            it[NAME] = name
            it[SETTINGS_PENDING] = true
        }
    }

    suspend fun settingsSent() {
        dataStore.edit { it.remove(SETTINGS_PENDING) }
    }

    suspend fun synced(at: Instant) {
        dataStore.edit { it[LAST_SYNC] = at.toEpochMilli() }
    }

    private fun readAccount(preferences: Preferences): SocialAccount? = SocialAccount(
        id = preferences[ID] ?: return null,
        name = preferences[NAME] ?: return null,
        code = FriendCode.parse(preferences[CODE] ?: return null) ?: return null,
    )

    private companion object {
        val ID = stringPreferencesKey("social_id")
        val NAME = stringPreferencesKey("social_name")
        val CODE = stringPreferencesKey("social_code")
        val SEALED_SEED = byteArrayPreferencesKey("social_seed")
        val SETTINGS_PENDING = booleanPreferencesKey("social_settings_pending")
        val LAST_SYNC = longPreferencesKey("social_last_sync")
        val HIDE_BODY_WEIGHT = booleanPreferencesKey("social_hide_body_weight")
        val HIDE_LOCATION = booleanPreferencesKey("social_hide_location")
        val SHARE_PHOTOS = booleanPreferencesKey("social_share_photos")
        val INVISIBLE = booleanPreferencesKey("social_invisible")
    }
}
