package io.github.danix29.irontier.presentation.components

import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first

/** The interface is only in Spanish, so numbers and dates are too, whatever the phone's language. */
val Spanish: Locale = Locale.forLanguageTag("es-ES")

fun formatDecimal(value: Double): String =
    NumberFormat.getNumberInstance(Spanish).apply {
        maximumFractionDigits = 2
        isGroupingUsed = false
    }.format(value)

fun formatWhole(value: Int): String = NumberFormat.getIntegerInstance(Spanish).format(value)

/** Accepts both decimal separators, because keyboards offer either. */
fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** Minutes and seconds, rounded up so that a countdown shows 0:00 only when it is over. */
fun formatCountdown(remaining: Duration): String {
    val seconds = (remaining.toMillis() + 999) / 1000
    return "%d:%02d".format(Spanish, seconds / 60, seconds % 60)
}

fun formatDate(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Spanish).withZone(zone).format(instant)

/** "lunes 28 dic". */
fun formatDay(date: LocalDate): String = DateTimeFormatter.ofPattern("EEEE d MMM", Spanish).format(date)

fun formatRange(range: IntRange): String = if (range.first == range.last) "${range.first}" else "${range.first}-${range.last}"
