package io.github.danix29.irontier.data.social

import android.util.Log
import io.github.danix29.irontier.data.local.SocialCacheEntity
import io.github.danix29.irontier.data.local.SocialDao
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.social.ObserveSnapshot
import io.github.danix29.irontier.domain.social.SharedSession
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Key of the last summary the server accepted. Without it, the next sync sends the summary again. */
internal const val SENT_SUMMARY = "sent_summary"

/** Everything that leaves the phone goes through here, one thing at a time and with the privacy settings always first. */
@Singleton
internal class SocialSender @Inject constructor(
    private val preferences: SocialPreferences,
    private val vault: IdentityVault,
    private val api: SocialApi,
    private val dao: SocialDao,
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val checkIns: CheckInRepository,
    private val observeSnapshot: ObserveSnapshot,
    private val photos: SharedPhotoCompressor,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    suspend fun <T> exclusively(action: suspend SocialSender.() -> T): T = mutex.withLock { action() }

    /** With the name and the privacy goes, once, the new key of an account of the first version. */
    suspend fun sendSettings() {
        upgradeIdentity()
        if (!preferences.areSettingsPending()) return
        val account = preferences.account.first() ?: return
        val privacy = preferences.privacy.first()
        val settings = SettingsDto(account.name, privacy)
        api.send(vault.identity(), "PUT", "/v1/me", SettingsDto.serializer(), settings)
        preferences.settingsSent(account.name, privacy)
    }

    /**
     * The server changes the key and keeps the account. If the answer is lost, asking again gives the same one. A refusal
     * for any other reason leaves things as they were: the old key is still valid until the server accepts the new one.
     */
    suspend fun upgradeIdentity() {
        val account = preferences.account.first() ?: return
        if (preferences.isHybrid()) return
        val seed = vault.key().seed
        val (key, registration) = withContext(Dispatchers.Default) {
            val key = HybridIdentity(seed)
            key to RegistrationDto(key.publicKey, previous = ClassicIdentity(seed).handOver(key.publicKey))
        }
        try {
            api.register(key, registration)
        } catch (error: SocialException) {
            if (error.error in WORTH_REPEATING) throw error
            Log.w(TAG, "the server refused the new key: ${error.error}")
            return
        }
        vault.upgraded(account.id)
    }

    /** Sessions first: they are what friends are waiting for. */
    suspend fun sendTraining() {
        if (preferences.privacy.first().invisible) return
        dao.pending().forEach { sendSession(it) }
        sendSummary()
    }

    private suspend fun sendSession(id: Long) {
        try {
            workouts.finishedSession(id)?.let { upload(it) }
        } catch (error: SocialException) {
            if (error.error in WORTH_REPEATING) throw error
            Log.w(TAG, "session dropped: ${error.error}")
        }
        dao.dequeue(id)
    }

    private suspend fun upload(finished: FinishedSession) {
        val privacy = preferences.privacy.first()
        val history = workouts.setsBefore(finished.session, finished.sets.mapTo(mutableSetOf()) { it.exerciseId })
        val catalog = exercises.exercises.first().associateBy { it.id }
        val shared = SharedSession.of(finished, history, catalog, privacy.hideLocation) ?: return
        api.send(vault.identity(), "POST", "/v1/sessions", SessionDto.serializer(), SessionDto(shared))

        val checkIn = finished.checkIn ?: return
        val isRecent = Duration.between(shared.workout.completedAt, clock.instant()) < PHOTO_LIFE
        if (privacy.sharePhotos && isRecent) sendPhoto(shared.id, checkIns.photoOf(checkIn))
    }

    private suspend fun sendPhoto(sessionId: Long, file: File) {
        val webp = try {
            photos.compress(withContext(Dispatchers.IO) { file.readBytes() })
        } catch (error: IOException) { // Deleted, or restored from a backup, which has no photos.
            Log.w(TAG, "photo not shared: ${error.javaClass.simpleName}")
            return
        }
        api.send(vault.identity(), "PUT", "/v1/sessions/$sessionId/photo", webp)
    }

    private suspend fun sendSummary() {
        val snapshot = observeSnapshot(preferences.privacy).first() ?: return
        val summary = SummaryDto(snapshot)
        val text = SocialJson.encodeToString(SummaryDto.serializer(), summary)
        if (dao.get(SENT_SUMMARY)?.body == text) return
        api.send(vault.identity(), "PUT", "/v1/me/summary", SummaryDto.serializer(), summary)
        dao.put(SocialCacheEntity(SENT_SUMMARY, etag = null, body = text))
    }

    private companion object {
        const val TAG = "SocialSender"

        /** The server deletes photos after this time. */
        val PHOTO_LIFE: Duration = Duration.ofHours(48)
        val WORTH_REPEATING =
            setOf(SocialError.OFFLINE, SocialError.UNAVAILABLE, SocialError.TOO_MANY_REQUESTS, SocialError.IDENTITY_LOST)
    }
}
