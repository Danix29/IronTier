package io.github.danix29.irontier.domain.gym

import java.time.DayOfWeek

/** Gyms that come with the app. Sources and what is only an estimate: docs/gimnasio.md. */
object GymCatalog {
    /** Bars of the official chart, from 6:00 to 23:00. Each day is drawn relative to its own peak, 55. */
    private val HILADOS_CHART = listOf(
        listOf(2, 22, 15, 20, 30, 30, 34, 31, 23, 20, 30, 33, 43, 55, 50, 39, 19, 15),
        listOf(2, 21, 17, 23, 36, 35, 39, 35, 29, 21, 31, 37, 55, 53, 54, 33, 26, 12),
        listOf(2, 20, 20, 17, 34, 26, 24, 26, 21, 18, 28, 37, 47, 55, 41, 39, 19, 13),
        listOf(2, 17, 13, 14, 24, 25, 32, 26, 17, 15, 24, 29, 36, 55, 41, 30, 19, 10),
        listOf(2, 26, 17, 23, 32, 31, 29, 26, 26, 14, 34, 41, 41, 55, 41, 32, 19, 12),
        listOf(2, 8, 18, 20, 30, 52, 55, 48, 32, 15, 17, 21, 26, 31, 31, 7, 2, 2),
        listOf(2, 4, 9, 26, 26, 44, 55, 50, 34, 18, 12, 15, 22, 34, 36, 9, 2, 2),
    )

    /** Own estimate of how busy each peak is compared with Monday's. */
    private val DAY_WEIGHTS = listOf(1.0, 1.0, 0.95, 0.9, 0.8, 0.65, 0.55)
    private const val CHART_PEAK = 55.0
    private const val FIRST_HOUR = 6

    private fun hoursOf(day: DayOfWeek) = OpeningHours(FIRST_HOUR, if (day >= DayOfWeek.SATURDAY) 21 else 24)

    val BASIC_FIT_HILADOS = GymProfile(
        id = "basic_fit_hilados",
        name = "Basic-Fit Calle Hilados (Torrejón de Ardoz)",
        address = "Calle Hilados 23, 28850 Torrejón de Ardoz",
        stations = Station.entries.associateWith { it.typicalUnits },
        hours = DayOfWeek.values().associateWith(::hoursOf),
        crowd = DayOfWeek.values().associateWith { day ->
            val chart = HILADOS_CHART[day.ordinal]
            List(GymProfile.HOURS) { hour ->
                val bar = if (hour in hoursOf(day)) chart[hour - FIRST_HOUR] else 0
                (bar / CHART_PEAK * DAY_WEIGHTS[day.ordinal] * 100).toInt()
            }
        },
        isBuiltIn = true,
    )

    val gyms: List<GymProfile> = listOf(BASIC_FIT_HILADOS)
}
