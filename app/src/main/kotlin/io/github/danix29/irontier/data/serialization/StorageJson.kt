package io.github.danix29.irontier.data.serialization

import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.model.StrengthStandard
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val StorageJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Persisted in the database and in backups: renaming anything here breaks existing data. */
@Serializable
internal sealed interface StrengthStandardDto {
    @Serializable
    @SerialName("relative_load")
    data class RelativeLoad(val anchor: MainLift, val proportion: Double) : StrengthStandardDto

    @Serializable
    @SerialName("repetitions")
    data class Repetitions(val masterMale: Int, val masterFemale: Int) : StrengthStandardDto

    @Serializable
    @SerialName("hold_time")
    data class HoldTime(val masterSeconds: Int) : StrengthStandardDto
}

internal fun StrengthStandard.toDto(): StrengthStandardDto = when (this) {
    is StrengthStandard.RelativeLoad -> StrengthStandardDto.RelativeLoad(anchor, proportion)
    is StrengthStandard.Repetitions -> StrengthStandardDto.Repetitions(masterMale, masterFemale)
    is StrengthStandard.HoldTime -> StrengthStandardDto.HoldTime(masterSeconds)
}

internal fun StrengthStandardDto.toDomain(): StrengthStandard = when (this) {
    is StrengthStandardDto.RelativeLoad -> StrengthStandard.RelativeLoad(anchor, proportion)
    is StrengthStandardDto.Repetitions -> StrengthStandard.Repetitions(masterMale, masterFemale)
    is StrengthStandardDto.HoldTime -> StrengthStandard.HoldTime(masterSeconds)
}
