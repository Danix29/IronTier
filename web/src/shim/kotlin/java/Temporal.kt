@file:Suppress("PackageDirectoryMismatch")

package java.time.temporal

import java.time.DayOfWeek
import java.time.LocalDate

class TemporalAdjuster internal constructor(internal val adjust: (LocalDate) -> LocalDate)

object TemporalAdjusters {
    fun previousOrSame(day: DayOfWeek) = TemporalAdjuster { date ->
        date.minusDays((date.dayOfWeek.value - day.value).mod(7).toLong())
    }
}
