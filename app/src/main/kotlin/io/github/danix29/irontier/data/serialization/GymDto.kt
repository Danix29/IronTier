package io.github.danix29.irontier.data.serialization

import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OpeningHours
import io.github.danix29.irontier.domain.gym.Station
import java.time.DayOfWeek
import kotlinx.serialization.Serializable

/** Persisted in the database and in backups: renaming anything here breaks existing data. */
@Serializable
internal data class GymDto(
    val id: String,
    val name: String,
    val address: String,
    val stations: Map<Station, Int>,
    val barKg: Double,
    val platesKg: List<Double>,
    val dumbbellStepKg: Double,
    val dumbbellMaxKg: Double,
    val stackStepKg: Double,
    val hours: Map<DayOfWeek, List<Int>>,
    val crowd: Map<DayOfWeek, List<Int>>,
    val isBuiltIn: Boolean,
)

internal fun GymProfile.toDto() = GymDto(
    id = id,
    name = name,
    address = address,
    stations = stations,
    barKg = loads.barKg,
    platesKg = loads.platesKg,
    dumbbellStepKg = loads.dumbbellStepKg,
    dumbbellMaxKg = loads.dumbbellMaxKg,
    stackStepKg = loads.stackStepKg,
    hours = hours.mapValues { (_, day) -> listOf(day.opens, day.closes) },
    crowd = crowd,
    isBuiltIn = isBuiltIn,
)

/** @throws IllegalArgumentException if the content is not a possible gym. */
internal fun GymDto.toDomain() = GymProfile(
    id = id,
    name = name,
    address = address,
    stations = stations,
    loads = GymLoads(barKg, platesKg, dumbbellStepKg, dumbbellMaxKg, stackStepKg),
    hours = hours.mapValues { (_, day) ->
        require(day.size == 2) { "opening hours need two values" }
        OpeningHours(day[0], day[1])
    },
    crowd = crowd,
    isBuiltIn = isBuiltIn,
)
