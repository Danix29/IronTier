package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.serialization.StorageJson
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.Tier
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

/** What a backup leaves out because it belongs to the device: the settings, the rest in progress and the tiers already celebrated. */
internal data class Preferences(
    val settings: TrainingSettings = TrainingSettings(),
    val rest: RestPeriod? = null,
    val ranks: BestRanks? = null,
) {
    fun encode(): String = StorageJson.encodeToString(
        PreferencesDto.serializer(),
        PreferencesDto(
            settings.restSound, settings.restVibration, settings.equipment.map { it.name }, rest?.endsAt?.toEpochMilli(), rest?.total?.toMillis(),
            ranks?.global?.name, ranks?.muscles.orEmpty().entries.associate { (muscle, tier) -> muscle.name to tier.name },
        ),
    )

    companion object {
        /** Unreadable preferences are not worth stopping for: they are set again in a moment. */
        fun decode(json: String?): Preferences {
            val dto = try {
                StorageJson.decodeFromString(PreferencesDto.serializer(), json ?: return Preferences())
            } catch (_: IllegalArgumentException) {
                return Preferences()
            }
            val equipment = Equipment.entries.filterTo(mutableSetOf()) { it.name in dto.equipment }
            val rest = if (dto.restEndsAt == null || dto.restTotal == null) null else RestPeriod(Instant.ofEpochMilli(dto.restEndsAt), Duration.ofMillis(dto.restTotal))
            return Preferences(TrainingSettings(dto.sound, dto.vibration, equipment), rest, ranksOf(dto))
        }

        private fun ranksOf(dto: PreferencesDto): BestRanks? {
            fun tier(name: String?) = Tier.entries.firstOrNull { it.name == name }
            val muscles = MuscleGroup.entries.mapNotNull { muscle -> tier(dto.bestTiers[muscle.name])?.let { muscle to it } }.toMap()
            return tier(dto.globalTier)?.let { BestRanks(muscles, it) }
        }
    }
}

@Serializable
internal class PreferencesDto(
    val sound: Boolean,
    val vibration: Boolean,
    val equipment: List<String>,
    val restEndsAt: Long? = null,
    val restTotal: Long? = null,
    val globalTier: String? = null,
    val bestTiers: Map<String, String> = emptyMap(),
)
