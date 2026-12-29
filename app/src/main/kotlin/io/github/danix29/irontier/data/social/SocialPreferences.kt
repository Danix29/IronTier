package io.github.danix29.irontier.data.social

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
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
    val privacy: Flow<SocialPrivacy> = preferences.map(::readPrivacy).distinctUntilChanged()

    val lastSync: Flow<Instant?> = preferences.map { it[LAST_SYNC]?.let(Instant::ofEpochMilli) }.distinctUntilChanged()

    suspend fun sealedSeed(): ByteArray? = preferences.first()[SEALED_SEED]

    /** False for an account of the first version whose new key the server has not accepted yet. */
    suspend fun isHybrid(): Boolean = preferences.first()[HYBRID] ?: false

    suspend fun upgraded() {
        dataStore.edit { it[HYBRID] = true }
    }

    /** Whether the server does not know the current name or privacy yet. */
    suspend fun areSettingsPending(): Boolean = preferences.first()[SETTINGS_PENDING] ?: false

    suspend fun open(account: SocialAccount, privacy: SocialPrivacy, sealedSeed: ByteArray) {
        dataStore.edit {
            it[ID] = account.id
            it[NAME] = account.name
            it[CODE] = account.code.value
            it[SEALED_SEED] = sealedSeed
            it[HYBRID] = true
            it.write(privacy)
            it.remove(SETTINGS_PENDING)
        }
    }

    suspend fun close() {
        dataStore.edit { preferences ->
            listOf(
                ID, NAME, CODE, SEALED_SEED, HYBRID, SETTINGS_PENDING, LAST_SYNC,
                HIDE_BODY_WEIGHT, HIDE_LOCATION, SHARE_PHOTOS, INVISIBLE,
            ).forEach { preferences.remove(it) }
        }
    }

    suspend fun save(privacy: SocialPrivacy) {
        dataStore.edit {
            it.write(privacy)
            it[SETTINGS_PENDING] = true
        }
    }

    private fun MutablePreferences.write(privacy: SocialPrivacy) {
        this[HIDE_BODY_WEIGHT] = privacy.hideBodyWeight
        this[HIDE_LOCATION] = privacy.hideLocation
        this[SHARE_PHOTOS] = privacy.sharePhotos
        this[INVISIBLE] = privacy.invisible
    }

    suspend fun rename(name: String) {
        dataStore.edit {
            it[NAME] = name
            it[SETTINGS_PENDING] = true
        }
    }

    /** What was changed while these travelled still has to be sent. */
    suspend fun settingsSent(name: String, privacy: SocialPrivacy) {
        dataStore.edit { if (it[NAME] == name && readPrivacy(it) == privacy) it.remove(SETTINGS_PENDING) }
    }

    suspend fun synced(at: Instant) {
        dataStore.edit { it[LAST_SYNC] = at.toEpochMilli() }
    }

    private fun readAccount(preferences: Preferences): SocialAccount? = SocialAccount(
        id = preferences[ID] ?: return null,
        name = preferences[NAME] ?: return null,
        code = FriendCode.parse(preferences[CODE] ?: return null) ?: return null,
    )

    private fun readPrivacy(preferences: Preferences): SocialPrivacy {
        val default = SocialPrivacy()
        return SocialPrivacy(
            hideBodyWeight = preferences[HIDE_BODY_WEIGHT] ?: default.hideBodyWeight,
            hideLocation = preferences[HIDE_LOCATION] ?: default.hideLocation,
            sharePhotos = preferences[SHARE_PHOTOS] ?: default.sharePhotos,
            invisible = preferences[INVISIBLE] ?: default.invisible,
        )
    }

    private companion object {
        val ID = stringPreferencesKey("social_id")
        val NAME = stringPreferencesKey("social_name")
        val CODE = stringPreferencesKey("social_code")
        val SEALED_SEED = byteArrayPreferencesKey("social_seed")
        val HYBRID = booleanPreferencesKey("social_hybrid")
        val SETTINGS_PENDING = booleanPreferencesKey("social_settings_pending")
        val LAST_SYNC = longPreferencesKey("social_last_sync")
        val HIDE_BODY_WEIGHT = booleanPreferencesKey("social_hide_body_weight")
        val HIDE_LOCATION = booleanPreferencesKey("social_hide_location")
        val SHARE_PHOTOS = booleanPreferencesKey("social_share_photos")
        val INVISIBLE = booleanPreferencesKey("social_invisible")
    }
}
