package io.github.danix29.irontier.web

import io.github.danix29.irontier.data.serialization.StorageJson
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.settings.TrainingSettings
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

/** What a backup leaves out because it belongs to the device: the settings and the rest in progress. */
internal data class Preferences(val settings: TrainingSettings = TrainingSettings(), val rest: RestPeriod? = null) {
    fun encode(): String = StorageJson.encodeToString(
        PreferencesDto.serializer(),
        PreferencesDto(
            settings.restSound, settings.restVibration, settings.equipment.map { it.name }, rest?.endsAt?.toEpochMilli(), rest?.total?.toMillis(),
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
            return Preferences(TrainingSettings(dto.sound, dto.vibration, equipment), rest)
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
)
