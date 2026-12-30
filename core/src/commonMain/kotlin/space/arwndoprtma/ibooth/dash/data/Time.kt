package space.arwndoprtma.ibooth.dash.data

import kotlin.time.Clock

internal const val DAY_MS = 86_400_000L

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** A point in time with millisecond precision. */
data class Instant(val millis: Long) : Comparable<Instant> {
    fun toEpochMilli() = millis
    fun isAfter(other: Instant) = millis > other.millis
    fun isBefore(other: Instant) = millis < other.millis
    override fun compareTo(other: Instant) = millis.compareTo(other.millis)
    override fun toString(): String = kotlin.time.Instant.fromEpochMilliseconds(millis).toString()

    companion object {
        fun now() = Instant(nowMillis())
        fun parse(value: String) = parseInstant(value) ?: throw IllegalArgumentException("Invalid timestamp: $value")
    }
}

/** A calendar date, stored as days since 1970-01-01. */
class LocalDate private constructor(val epochDay: Long) : Comparable<LocalDate> {
    val year: Int
    val month: Int
    val day: Int

    init {
        val z = epochDay + 719_468
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        day = (doy - (153 * mp + 2) / 5 + 1).toInt()
        month = (if (mp < 10) mp + 3 else mp - 9).toInt()
        year = (yoe + era * 400 + if (month <= 2) 1 else 0).toInt()
    }

    fun plusDays(days: Long) = LocalDate(epochDay + days)
    fun minusDays(days: Long) = LocalDate(epochDay - days)
    override fun compareTo(other: LocalDate) = epochDay.compareTo(other.epochDay)
    override fun equals(other: Any?) = other is LocalDate && other.epochDay == epochDay
    override fun hashCode() = epochDay.hashCode()
    override fun toString() = "${year.toString().padStart(4, '0')}-${pad2(month)}-${pad2(day)}"

    companion object {
        fun ofEpochDay(day: Long) = LocalDate(day)

        fun of(year: Int, month: Int, day: Int): LocalDate {
            require(month in 1..12 && day in 1..31) { "Invalid date" }
            val y = (if (month <= 2) year - 1 else year).toLong()
            val era = y.floorDiv(400L)
            val yoe = y - era * 400
            val doy = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            val date = LocalDate(era * 146_097 + doe - 719_468)
            require(date.day == day) { "Invalid date" }
            return date
        }

        fun parse(value: String): LocalDate {
            val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").matchEntire(value) ?: throw IllegalArgumentException("Invalid date: $value")
            val (y, mo, d) = m.destructured
            return of(y.toInt(), mo.toInt(), d.toInt())
        }
    }
}

internal fun pad2(v: Int) = v.toString().padStart(2, '0')

private val TIMESTAMP = Regex("^(\\d{4})-(\\d{2})-(\\d{2})[T ](\\d{2}):(\\d{2})(?::(\\d{2})(?:[.,](\\d+))?)?(Z|z|[+-]\\d{2}(?::?\\d{2})?)$")

/** Parses ISO-8601 timestamps with an offset, as returned by Postgres. */
fun parseInstant(value: String?): Instant? {
    val g = TIMESTAMP.matchEntire(value ?: return null)?.groupValues ?: return null
    val date = runCatching { LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt()) }.getOrNull() ?: return null
    val h = g[4].toInt(); val m = g[5].toInt(); val s = g[6].ifEmpty { "0" }.toInt()
    if (h > 23 || m > 59 || s > 59) return null
    val ms = g[7].padEnd(3, '0').take(3).toInt()
    val zone = g[8]
    val offset = if (zone.equals("z", true)) 0 else {
        val digits = zone.drop(1).replace(":", "")
        val mins = digits.take(2).toInt() * 60 + digits.drop(2).ifEmpty { "0" }.toInt()
        if (zone[0] == '-') -mins else mins
    }
    return Instant(date.epochDay * DAY_MS + ((h * 60L + m - offset) * 60 + s) * 1000 + ms)
}
