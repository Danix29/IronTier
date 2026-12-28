package io.github.danix29.irontier.data.local

import androidx.room.TypeConverter
import io.github.danix29.irontier.data.serialization.StorageJson
import io.github.danix29.irontier.data.serialization.StrengthStandardDto
import io.github.danix29.irontier.data.serialization.toDomain
import io.github.danix29.irontier.data.serialization.toDto
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.StrengthStandard
import java.time.Instant
import java.time.LocalDate

/** Room already stores enums by name. */
internal class Converters {
    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun dateToText(value: LocalDate): String = value.toString()

    @TypeConverter
    fun textToDate(value: String): LocalDate = LocalDate.parse(value)

    @TypeConverter
    fun stimulusToJson(value: Map<MuscleGroup, Double>): String = StorageJson.encodeToString(value)

    @TypeConverter
    fun jsonToStimulus(value: String): Map<MuscleGroup, Double> = StorageJson.decodeFromString(value)

    @TypeConverter
    fun musclesToJson(value: Set<MuscleGroup>): String = StorageJson.encodeToString(value)

    @TypeConverter
    fun jsonToMuscles(value: String): Set<MuscleGroup> = StorageJson.decodeFromString(value)

    @TypeConverter
    fun standardToJson(value: StrengthStandard?): String? = value?.let { StorageJson.encodeToString(it.toDto()) }

    @TypeConverter
    fun jsonToStandard(value: String?): StrengthStandard? =
        value?.let { StorageJson.decodeFromString<StrengthStandardDto>(it).toDomain() }
}
