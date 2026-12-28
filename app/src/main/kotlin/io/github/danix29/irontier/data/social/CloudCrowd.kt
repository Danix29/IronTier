package io.github.danix29.irontier.data.social

import android.util.Log
import io.github.danix29.irontier.data.local.SocialCacheEntity
import io.github.danix29.irontier.data.local.SocialDao
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.di.ApplicationScope
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.social.SocialException
import java.time.DayOfWeek
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** What the gyms need from the online mode. */
internal interface CommunityCrowd {
    val shared: Flow<List<SharedOccupancy>>

    suspend fun contribute(report: OccupancyReport)
}

/** How full the gym is according to everyone. Only for gyms that come with the app and only with the online mode on. */
internal class CloudCrowd @Inject constructor(
    private val preferences: SocialPreferences,
    private val settings: UserPreferencesStore,
    private val vault: IdentityVault,
    private val api: SocialApi,
    private val dao: SocialDao,
    private val sender: SocialSender,
    @param:ApplicationScope private val scope: CoroutineScope,
) : CommunityCrowd {
    override val shared: Flow<List<SharedOccupancy>> =
        dao.stored(CROWD, OccupancyFeedDto.serializer()) { it.toDomain() }.map { it.orEmpty() }

    /** Travels with the synchronisation of the circle, so it never wakes the radio by itself. */
    suspend fun refresh() {
        val gymId = settings.activeGymId.first() ?: GymCatalog.gyms.first().id
        if (GymCatalog.gyms.none { it.id == gymId }) return
        val response = api.get(vault.identity(), pathOf(gymId), dao.get(CROWD)?.etag)
        if (!response.isUnchanged) dao.put(SocialCacheEntity(CROWD, response.etag, response.body.decodeToString()))
    }

    /** Best effort: one report more or less does not matter, so it is never retried. */
    override suspend fun contribute(report: OccupancyReport) {
        if (GymCatalog.gyms.none { it.id == report.gymId }) return
        if (preferences.account.first() == null || preferences.privacy.first().invisible) return
        scope.launch {
            try {
                sender.exclusively {
                    if (preferences.account.first() == null) return@exclusively
                    sendSettings()
                    api.send(vault.identity(), "POST", pathOf(report.gymId), OccupancyDto.serializer(), OccupancyDto(report))
                }
            } catch (error: SocialException) {
                Log.i("CloudCrowd", "report not shared: ${error.error}")
            }
        }
    }

    private fun pathOf(gymId: String) = "/v1/gyms/$gymId/occupancy"

    private companion object {
        const val CROWD = "crowd"
    }
}

@Serializable
internal data class OccupancyDto(val day: Int, val hour: Int, val percent: Int) {
    constructor(report: OccupancyReport) : this(report.dayOfWeek.value, report.hour, report.level.percent)
}

@Serializable
internal data class OccupancyFeedDto(val gymId: String, val hours: List<Hour>) {
    @Serializable
    data class Hour(val day: Int, val hour: Int, val percent: Int, val reports: Int)

    fun toDomain() = hours.map { SharedOccupancy(gymId, DayOfWeek.of(it.day), it.hour, it.percent, it.reports) }
}
