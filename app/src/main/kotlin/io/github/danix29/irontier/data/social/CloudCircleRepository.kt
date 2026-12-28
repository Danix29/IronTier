package io.github.danix29.irontier.data.social

import android.util.Log
import android.util.LruCache
import io.github.danix29.irontier.data.local.SocialCacheEntity
import io.github.danix29.irontier.data.local.SocialDao
import io.github.danix29.irontier.data.local.SocialOutboxEntity
import io.github.danix29.irontier.di.ApplicationScope
import io.github.danix29.irontier.domain.social.Circle
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.FeedEntry
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.ObserveSnapshot
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialSnapshot
import io.github.danix29.irontier.domain.social.WeeklyChallenge
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.DeserializationStrategy

private const val FRIENDS = "friends"
private const val FEED = "feed"
private const val CHALLENGE = "challenge"
private const val GHOST = "ghost"

/** Of 80 KB each at most, only in memory. */
private const val MAX_PHOTOS = 20

@Singleton
internal class CloudCircleRepository @Inject constructor(
    private val preferences: SocialPreferences,
    private val vault: IdentityVault,
    private val api: SocialApi,
    private val dao: SocialDao,
    private val sender: SocialSender,
    private val crowd: CloudCrowd,
    observeSnapshot: ObserveSnapshot,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val clock: Clock,
    private val zone: ZoneId,
) : CircleRepository {
    override val circle: Flow<Circle> = dao.stored(FRIENDS, FriendsDto.serializer()) { it.toDomain() }.map { it ?: Circle() }

    override val feed: Flow<List<FeedEntry>> =
        dao.stored(FEED, FeedDto.serializer()) { feed -> feed.sessions.map { it.toDomain() } }.map { it.orEmpty() }

    override val snapshot: Flow<SocialSnapshot?> = observeSnapshot(preferences.privacy)

    override val challenge: Flow<WeeklyChallenge?> =
        dao.stored(CHALLENGE, ChallengeDto.serializer()) { it.toDomain() }.map { it?.takeIf { goal -> goal.isCurrent(today()) } }

    override val lastSync: Flow<Instant?> = preferences.lastSync

    override suspend fun sync() = ifOnline {
        sendSettings()
        sendTraining()
        refresh(FRIENDS, "/v1/friends")
        refresh(FEED, "/v1/feed")
        chooseChallenge()
        crowd.refresh()
        preferences.synced(clock.instant())
    }

    override suspend fun share(sessionId: Long) {
        if (preferences.account.first() == null || preferences.privacy.first().invisible) return
        dao.enqueue(SocialOutboxEntity(sessionId))
        scope.launch {
            try {
                ifOnline {
                    sendSettings()
                    sendTraining()
                }
            } catch (error: SocialException) {
                Log.i("CloudCircleRepository", "session waits for the next sync: ${error.error}")
            }
        }
    }

    override suspend fun invite(code: FriendCode) = change {
        api.send(vault.identity(), "POST", "/v1/friends", FriendRequestDto.serializer(), FriendRequestDto(code.value))
    }

    override suspend fun accept(id: String) = change { api.send(vault.identity(), "POST", "/v1/friends/$id/accept") }

    override suspend fun remove(id: String) = change {
        api.send(vault.identity(), "DELETE", "/v1/friends/$id")
        refresh(FEED, "/v1/feed")
    }

    /** The server is always asked, because the owner may have deleted it, but an unchanged one is not sent again. */
    override suspend fun photo(entry: FeedEntry): ByteArray {
        val path = "/v1/users/${entry.userId}/sessions/${entry.sessionId}/photo"
        val copy = photos[path]
        val response = api.get(vault.identity(), path, copy?.etag)
        if (copy != null && response.isUnchanged) return copy.body
        photos.put(path, response)
        return response.body
    }

    private val photos = LruCache<String, ApiResponse>(MAX_PHOTOS)

    private suspend fun change(request: suspend () -> Unit) = ifOnline {
        sendSettings()
        request()
        refresh(FRIENDS, "/v1/friends")
    }

    /** Leaving while something waits for its turn must not send it afterwards. */
    private suspend fun ifOnline(action: suspend SocialSender.() -> Unit) = sender.exclusively {
        if (preferences.account.first() != null) action()
    }

    private suspend fun refresh(key: String, path: String) {
        val response = api.get(vault.identity(), path, dao.get(key)?.etag)
        if (!response.isUnchanged) dao.put(SocialCacheEntity(key, response.etag, response.body.decodeToString()))
    }

    private suspend fun chooseChallenge() {
        if (challenge.first() != null) return
        val snapshot = snapshot.first() ?: return
        val goal = circle.first().weakPoint(snapshot)
        if (goal == null) {
            dao.remove(CHALLENGE)
        } else {
            dao.store(CHALLENGE, ChallengeDto.serializer(), ChallengeDto(WeeklyChallenge(snapshot.weekStart, goal)))
        }
    }

    private fun today(): LocalDate = clock.instant().atZone(zone).toLocalDate()
}

internal class CloudGhostRepository @Inject constructor(
    private val vault: IdentityVault,
    private val api: SocialApi,
    private val dao: SocialDao,
) : GhostRepository {
    override val rival: Flow<GhostRival?> = dao.stored(GHOST, GhostDto.serializer()) { it.toDomain() }

    override suspend fun challenge(entry: FeedEntry) {
        val response = api.get(vault.identity(), "/v1/users/${entry.userId}/sessions/${entry.sessionId}/ghost")
        dao.store(GHOST, GhostDto.serializer(), decodeOrThrow(GhostDto.serializer(), response.body).copy(name = entry.name))
    }

    override suspend fun dismiss() = dao.remove(GHOST)
}

/** A stored copy that can no longer be read is as good as none: the next sync replaces it. */
internal fun <T, R> SocialDao.stored(key: String, strategy: DeserializationStrategy<T>, map: (T) -> R): Flow<R?> =
    observe(key).distinctUntilChanged().map { entry ->
        try {
            entry?.let { map(SocialJson.decodeFromString(strategy, it.body)) }
        } catch (error: IllegalArgumentException) { // Also covers SerializationException.
            Log.w("SocialDao", "stored $key is damaged: ${error.javaClass.simpleName}")
            null
        } catch (error: java.time.DateTimeException) {
            Log.w("SocialDao", "stored $key is damaged: ${error.javaClass.simpleName}")
            null
        }
    }.flowOn(Dispatchers.Default)

private suspend fun <T> SocialDao.store(key: String, serializer: kotlinx.serialization.SerializationStrategy<T>, value: T) =
    put(SocialCacheEntity(key, etag = null, body = SocialJson.encodeToString(serializer, value)))
