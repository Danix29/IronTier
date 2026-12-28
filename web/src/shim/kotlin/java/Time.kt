@file:Suppress("PackageDirectoryMismatch")

package java.time

import java.time.temporal.TemporalAdjuster
import kotlin.js.Date

// The part of java.time that the domain uses, with the same behaviour, so the domain compiles unchanged for the browser.

class DateTimeException(message: String) : RuntimeException(message)

private const val MILLIS_PER_DAY = 86_400_000L

class Duration private constructor(private val millis: Long) : Comparable<Duration> {
    val seconds: Long get() = millis.floorDiv(1000L)

    fun toMillis() = millis
    fun toMinutes() = millis / 60_000L
    fun toHours() = millis / 3_600_000L
    fun toDays() = millis / MILLIS_PER_DAY
    fun plus(other: Duration) = Duration(millis + other.millis)
    fun abs() = Duration(kotlin.math.abs(millis))

    override fun compareTo(other: Duration) = millis.compareTo(other.millis)
    override fun equals(other: Any?) = other is Duration && other.millis == millis
    override fun hashCode() = millis.hashCode()
    override fun toString() = "$millis ms"

    companion object {
        val ZERO = Duration(0)

        fun ofMillis(millis: Long) = Duration(millis)
        fun ofSeconds(seconds: Long) = Duration(seconds * 1000L)
        fun ofMinutes(minutes: Long) = Duration(minutes * 60_000L)
        fun ofHours(hours: Long) = Duration(hours * 3_600_000L)
        fun ofDays(days: Long) = Duration(days * MILLIS_PER_DAY)
        fun between(start: Instant, end: Instant) = Duration(end.toEpochMilli() - start.toEpochMilli())
    }
}

class Instant private constructor(private val millis: Long) : Comparable<Instant> {
    val epochSecond: Long get() = millis.floorDiv(1000L)

    fun toEpochMilli() = millis
    operator fun plus(duration: Duration) = Instant(millis + duration.toMillis())
    operator fun minus(duration: Duration) = Instant(millis - duration.toMillis())
    fun plusSeconds(seconds: Long) = Instant(millis + seconds * 1000L)
    fun minusSeconds(seconds: Long) = Instant(millis - seconds * 1000L)
    fun plusMillis(amount: Long) = Instant(millis + amount)
    fun atZone(zone: ZoneId): ZonedDateTime = zone.at(this)

    override fun compareTo(other: Instant) = millis.compareTo(other.millis)
    override fun equals(other: Any?) = other is Instant && other.millis == millis
    override fun hashCode() = millis.hashCode()

    /** ISO 8601 in UTC, without decimals when there are none, as in Java. */
    override fun toString() = Date(millis.toDouble()).toISOString().replace(".000Z", "Z")

    companion object {
        val EPOCH = Instant(0)

        fun ofEpochMilli(millis: Long) = Instant(millis)
        fun ofEpochSecond(seconds: Long) = Instant(seconds * 1000L)
        fun parse(text: String): Instant = Date.parse(text).let {
            if (it.isNaN()) throw DateTimeException("invalid instant: $text") else Instant(it.toLong())
        }
    }
}

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY,
    ;

    val value: Int get() = ordinal + 1

    fun plus(days: Long): DayOfWeek = entries[(ordinal + days).mod(7)]

    companion object {
        fun of(value: Int): DayOfWeek = entries.getOrNull(value - 1) ?: throw DateTimeException("invalid day of week: $value")
    }
}

/** Days since 1970 in the proleptic Gregorian calendar. */
class LocalDate private constructor(private val epochDay: Long) : Comparable<LocalDate> {
    private val date = Date(epochDay.toDouble() * MILLIS_PER_DAY)
    val year: Int get() = date.getUTCFullYear()
    val monthValue: Int get() = date.getUTCMonth() + 1
    val dayOfMonth: Int get() = date.getUTCDate()
    val dayOfWeek: DayOfWeek get() = DayOfWeek.entries[(epochDay + 3).mod(7)]

    fun toEpochDay() = epochDay
    fun plusDays(days: Long) = LocalDate(epochDay + days)
    fun minusDays(days: Long) = LocalDate(epochDay - days)
    fun plusWeeks(weeks: Long) = LocalDate(epochDay + weeks * 7)
    fun minusWeeks(weeks: Long) = LocalDate(epochDay - weeks * 7)
    fun minusYears(years: Long): LocalDate = shifted(-years)
    fun plusYears(years: Long): LocalDate = shifted(years)
    fun with(adjuster: TemporalAdjuster): LocalDate = adjuster.adjust(this)
    fun atStartOfDay(zone: ZoneId): ZonedDateTime = zone.startOf(this)
    fun isBefore(other: LocalDate) = this < other
    fun isAfter(other: LocalDate) = this > other

    /** The 29th of February becomes the 28th when the year has none. */
    private fun shifted(years: Long): LocalDate {
        val year = this.year + years.toInt()
        return if (monthValue == 2 && dayOfMonth == 29 && !isLeap(year)) of(year, 2, 28) else of(year, monthValue, dayOfMonth)
    }

    override fun compareTo(other: LocalDate) = epochDay.compareTo(other.epochDay)
    override fun equals(other: Any?) = other is LocalDate && other.epochDay == epochDay
    override fun hashCode() = epochDay.hashCode()
    override fun toString() = "${pad(year, 4)}-${pad(monthValue, 2)}-${pad(dayOfMonth, 2)}"

    companion object {
        private val ISO = Regex("(\\d{4})-(\\d{2})-(\\d{2})")

        fun of(year: Int, month: Int, day: Int): LocalDate {
            val date = Date(0.0)
            date.asDynamic().setUTCFullYear(year, month - 1, day)
            val result = LocalDate((date.getTime() / MILLIS_PER_DAY).toLong())
            // JavaScript accepts the 31st of February and moves on; Java does not.
            if (month !in 1..12 || result.year != year || result.monthValue != month || result.dayOfMonth != day) {
                throw DateTimeException("invalid date: $year-$month-$day")
            }
            return result
        }

        fun ofEpochDay(day: Long) = LocalDate(day)

        fun parse(text: String): LocalDate {
            val (year, month, day) = ISO.matchEntire(text)?.destructured ?: throw DateTimeException("invalid date: $text")
            return of(year.toInt(), month.toInt(), day.toInt())
        }

        fun now(clock: Clock): LocalDate = clock.instant().atZone(clock.zone).toLocalDate()

        private fun isLeap(year: Int) = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
        private fun pad(value: Int, length: Int) = value.toString().padStart(length, '0')
    }
}

class ZonedDateTime internal constructor(private val instant: Instant, private val date: LocalDate, val hour: Int, val minute: Int) {
    val dayOfWeek: DayOfWeek get() = date.dayOfWeek

    fun toLocalDate() = date
    fun toInstant() = instant
}

/** Only the zone of the browser and UTC: nothing else can be asked for without a database of time zones. */
abstract class ZoneId internal constructor() {
    internal abstract fun at(instant: Instant): ZonedDateTime
    internal abstract fun startOf(date: LocalDate): ZonedDateTime

    private object Browser : ZoneId() {
        override fun at(instant: Instant): ZonedDateTime {
            val date = Date(instant.toEpochMilli().toDouble())
            return ZonedDateTime(
                instant, LocalDate.of(date.getFullYear(), date.getMonth() + 1, date.getDate()), date.getHours(), date.getMinutes(),
            )
        }

        override fun startOf(date: LocalDate): ZonedDateTime =
            at(Instant.ofEpochMilli(Date(date.year, date.monthValue - 1, date.dayOfMonth).getTime().toLong()))
    }

    companion object {
        fun systemDefault(): ZoneId = Browser
    }
}

class ZoneOffset private constructor() : ZoneId() {
    override fun at(instant: Instant): ZonedDateTime {
        val day = instant.toEpochMilli().floorDiv(MILLIS_PER_DAY)
        val minutes = (instant.toEpochMilli().mod(MILLIS_PER_DAY) / 60_000L).toInt()
        return ZonedDateTime(instant, LocalDate.ofEpochDay(day), minutes / 60, minutes % 60)
    }

    override fun startOf(date: LocalDate) = at(Instant.ofEpochMilli(date.toEpochDay() * MILLIS_PER_DAY))

    companion object {
        val UTC = ZoneOffset()
    }
}

abstract class Clock {
    abstract val zone: ZoneId

    abstract fun instant(): Instant

    fun millis() = instant().toEpochMilli()

    fun withZone(zone: ZoneId): Clock = of(zone, ::instant)

    companion object {
        fun systemUTC(): Clock = of(ZoneOffset.UTC) { Instant.ofEpochMilli(Date.now().toLong()) }
        fun fixed(instant: Instant, zone: ZoneId): Clock = of(zone) { instant }

        private fun of(zone: ZoneId, now: () -> Instant): Clock = object : Clock() {
            override val zone = zone
            override fun instant() = now()
        }
    }
}

class Period private constructor(val years: Int) {
    companion object {
        /** Only whole years are ever needed. */
        fun between(start: LocalDate, end: LocalDate): Period {
            val years = end.year - start.year
            val hasBirthdayPassed = end.monthValue > start.monthValue || (end.monthValue == start.monthValue && end.dayOfMonth >= start.dayOfMonth)
            return Period(if (hasBirthdayPassed) years else years - 1)
        }
    }
}
