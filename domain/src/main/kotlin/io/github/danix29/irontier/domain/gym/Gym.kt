package io.github.danix29.irontier.domain.gym

import io.github.danix29.irontier.domain.model.PerformedSet
import java.time.DayOfWeek

enum class Zone { FREE_WEIGHTS, MACHINES, CABLES, FLOOR }

/**
 * A place that one person occupies while training.
 *
 * @property label user-facing name, in Spanish like the rest of the catalog data.
 * @property contention how disputed it is at rush hour with [typicalUnits], from 0 to 1. Own estimate.
 * @property setupSeconds time to load, adjust and clean it. Own estimate.
 */
enum class Station(val label: String, val zone: Zone, val contention: Double, val typicalUnits: Int, val setupSeconds: Int) {
    RACK("Rack de sentadillas", Zone.FREE_WEIGHTS, 0.90, 2, 120),
    BENCH("Press de banca olímpico", Zone.FREE_WEIGHTS, 0.95, 2, 90),
    PLATFORM("Barra y discos en plataforma", Zone.FREE_WEIGHTS, 0.70, 2, 90),
    DUMBBELLS("Mancuernas y banco", Zone.FREE_WEIGHTS, 0.50, 8, 30),
    CABLES("Poleas", Zone.CABLES, 0.85, 4, 40),
    LAT_PULLDOWN("Jalón al pecho", Zone.CABLES, 0.70, 2, 30),
    CHEST_PRESS("Máquina de press de pecho", Zone.MACHINES, 0.50, 2, 30),
    PEC_DECK("Contractora", Zone.MACHINES, 0.55, 1, 30),
    SHOULDER_PRESS("Máquina de press de hombros", Zone.MACHINES, 0.45, 1, 30),
    ROW_MACHINE("Máquina de remo", Zone.MACHINES, 0.50, 1, 30),
    ASSISTED_MACHINE("Dominadas y fondos asistidos", Zone.MACHINES, 0.45, 1, 30),
    LEG_PRESS("Prensa de piernas", Zone.MACHINES, 0.60, 2, 60),
    LEG_EXTENSION("Extensión de cuádriceps", Zone.MACHINES, 0.50, 2, 30),
    LEG_CURL("Curl femoral", Zone.MACHINES, 0.50, 2, 30),
    CALF_MACHINE("Máquina de gemelos", Zone.MACHINES, 0.35, 1, 30),
    BACK_EXTENSION("Banco lumbar", Zone.FLOOR, 0.25, 1, 20),
    OTHER_MACHINE("Otra máquina", Zone.MACHINES, 0.50, 1, 30),
    PULL_UP_BAR("Barra de dominadas", Zone.FLOOR, 0.35, 2, 15),
    DIP_STATION("Paralelas", Zone.FLOOR, 0.35, 1, 15),
    MATS("Colchonetas y suelo", Zone.FLOOR, 0.15, 6, 15),
}

/**
 * What can be loaded.
 *
 * @property dumbbellStepKg jump between two dumbbells, per hand.
 * @property stackStepKg jump between two pins of a machine or cable.
 */
data class GymLoads(
    val barKg: Double = 20.0,
    val platesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val dumbbellStepKg: Double = 2.0,
    val dumbbellMaxKg: Double = 40.0,
    val stackStepKg: Double = 5.0,
) {
    init {
        require(barKg in 0.0..30.0) { "barKg out of range: $barKg" }
        require(platesKg.isNotEmpty() && platesKg.all { it in PLATE_RANGE_KG }) { "there must be plates, all of them in $PLATE_RANGE_KG" }
        require(dumbbellStepKg > 0 && dumbbellMaxKg >= dumbbellStepKg) { "invalid dumbbells" }
        require(stackStepKg > 0) { "stackStepKg must be positive, was $stackStepKg" }
    }

    internal val side by lazy { PlateSums(platesKg, (PerformedSet.MAX_WEIGHT_KG - barKg) / 2) }

    companion object {
        val PLATE_RANGE_KG = 0.25..50.0
    }
}

/** @property closes hour after the last one, up to 24. */
data class OpeningHours(val opens: Int, val closes: Int) {
    init {
        require(opens in 0..23 && closes in opens + 1..24) { "invalid opening hours: $opens-$closes" }
    }

    operator fun contains(hour: Int): Boolean = hour in opens until closes
}

/**
 * @property stations units of each station. A missing one is not in the gym.
 * @property hours days without hours are closed.
 * @property crowd expected occupancy, 0-100, for each day and hour. Empty when unknown.
 */
data class GymProfile(
    val id: String,
    val name: String,
    val address: String = "",
    val stations: Map<Station, Int>,
    val loads: GymLoads = GymLoads(),
    val hours: Map<DayOfWeek, OpeningHours> = emptyMap(),
    val crowd: Map<DayOfWeek, List<Int>> = emptyMap(),
    val isBuiltIn: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(name.isNotBlank() && name.length <= MAX_NAME_LENGTH) { "invalid name" }
        require(stations.values.all { it in UNITS_RANGE }) { "units must be in $UNITS_RANGE: $stations" }
        require(crowd.values.all { day -> day.size == HOURS && day.all { it in 0..100 } }) { "crowd needs 24 values in 0..100" }
    }

    fun has(station: Station): Boolean = station in stations

    /** Contention with the units this gym really has. */
    fun contentionOf(station: Station): Double {
        val units = stations[station] ?: return 1.0
        return (station.contention * kotlin.math.sqrt(station.typicalUnits.toDouble() / units)).coerceAtMost(1.0)
    }

    companion object {
        const val MAX_NAME_LENGTH = 80
        const val HOURS = 24
        val UNITS_RANGE = 1..50

        /** Everything available and nothing known about the crowd. */
        fun complete(id: String, name: String) =
            GymProfile(id, name, stations = Station.entries.associateWith { it.typicalUnits })
    }
}
