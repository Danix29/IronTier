@file:Suppress("PackageDirectoryMismatch")

package io.github.danix29.irontier.presentation.components

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.js.Date

// Same functions as Format.kt in the app, on top of the formats of the browser.

private fun numberFormat(decimals: Int, grouping: dynamic): dynamic {
    val options = js("({})")
    options.maximumFractionDigits = decimals
    options.useGrouping = grouping
    // Java rounds halves to the even digit.
    options.roundingMode = "halfEven"
    return js("new Intl.NumberFormat('es-ES', options)")
}

private val decimals = numberFormat(2, false)
private val whole = numberFormat(0, "always")

fun formatDecimal(value: Double): String = decimals.format(value) as String

fun formatWhole(value: Int): String = whole.format(value) as String

fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

fun formatCountdown(remaining: Duration): String {
    val seconds = (remaining.toMillis() + 999) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

private val DAYS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

fun formatDay(date: LocalDate): String = "${DAYS[date.dayOfWeek.ordinal]} ${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}"

fun formatDate(instant: Instant): String {
    val date = Date(instant.toEpochMilli().toDouble())
    val time = "${date.getHours().toString().padStart(2, '0')}:${date.getMinutes().toString().padStart(2, '0')}"
    return "${date.getDate()} ${MONTHS[date.getMonth()]} ${date.getFullYear()}, $time"
}

fun formatRange(range: IntRange): String = if (range.first == range.last) "${range.first}" else "${range.first}-${range.last}"
