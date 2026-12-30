package space.arwndoprtma.ibooth.dash.data

import kotlin.math.abs
import kotlin.math.roundToLong

private const val WIB_MS = 7 * 3_600_000L

enum class AppLocale(val separator: Char, val months: List<String>) {
    ID('.', listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")),
    EN(',', listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")),
}

fun wibDate(instant: Instant): LocalDate = LocalDate.ofEpochDay((instant.millis + WIB_MS).floorDiv(DAY_MS))

fun wibStart(date: LocalDate): Instant = Instant(date.epochDay * DAY_MS - WIB_MS)

private fun wibSecondOfDay(instant: Instant) = ((instant.millis + WIB_MS).mod(DAY_MS) / 1000).toInt()

fun formatNumber(value: Long, locale: AppLocale = AppLocale.ID): String {
    val digits = value.toString().removePrefix("-")
    val grouped = digits.reversed().chunked(3).joinToString(locale.separator.toString()).reversed()
    return if (value < 0) "-$grouped" else grouped
}

fun formatIdr(value: Long): String = "Rp ${formatNumber(value)}"

/** Formats with a fixed number of decimals using a dot separator. */
fun fixed(value: Double, decimals: Int): String {
    var scale = 1L
    repeat(decimals) { scale *= 10 }
    val scaled = (abs(value) * scale).roundToLong()
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return "$sign${scaled / scale}.${(scaled % scale).toString().padStart(decimals, '0')}"
}

fun formatDayMonth(date: LocalDate, locale: AppLocale) = "${pad2(date.day)} ${locale.months[date.month - 1]}"

fun formatWib(value: String?, locale: AppLocale): String {
    val instant = parseInstant(value) ?: return "-"
    val s = wibSecondOfDay(instant)
    return "${formatDayMonth(wibDate(instant), locale)}, ${pad2(s / 3600)}:${pad2(s / 60 % 60)}"
}

fun formatWibFull(value: String?, locale: AppLocale): String {
    val instant = parseInstant(value) ?: return "-"
    val date = wibDate(instant)
    val s = wibSecondOfDay(instant)
    return "${formatDayMonth(date, locale)} ${date.year}, ${pad2(s / 3600)}:${pad2(s / 60 % 60)}:${pad2(s % 60)}"
}

fun formatDiskMb(mb: Long?): String = when {
    mb == null || mb < 0 -> "-"
    mb >= 1024 -> "${fixed(mb / 1024.0, 1)} GB"
    else -> "$mb MB"
}

fun DeviceCommand.isPending(now: Instant = Instant.now()): Boolean =
    status == "pending" && parseInstant(createdAt)?.let { now.toEpochMilli() - it.toEpochMilli() < 600_000 } == true

fun csvEscape(value: Any?): String {
    val str = value?.toString().orEmpty()
    return if (str.any { it == '"' || it == ',' || it == '\r' || it == '\n' }) "\"${str.replace("\"", "\"\"")}\"" else str
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "${fixed(bytes / (1L shl 30).toDouble(), 1)} GB"
    bytes >= 1L shl 20 -> "${fixed(bytes / (1L shl 20).toDouble(), 1)} MB"
    bytes >= 1L shl 10 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

fun isDeviceOnline(lastSeenAt: String?, now: Instant = Instant.now()): Boolean {
    val seen = parseInstant(lastSeenAt) ?: return false
    val diff = now.toEpochMilli() - seen.toEpochMilli()
    return diff in -30_000..120_000
}

fun isHardwareIssue(status: String?): Boolean = status?.lowercase() in setOf("error", "disconnected", "offline")

fun isWithinOperatingHours(device: KioskDevice, now: Instant = Instant.now()): Boolean {
    if (!device.operatingHoursEnabled) return true
    val open = minutes(device.openTime) ?: return true
    val close = minutes(device.closeTime) ?: return true
    if (open == close) return true
    val current = wibSecondOfDay(now) / 60
    return if (open < close) current in open until close else current >= open || current < close
}

private fun minutes(value: String?): Int? {
    if (value == null || !HHMM.matches(value)) return null
    val (h, m) = value.split(":").map(String::toInt)
    return h * 60 + m
}

val HHMM = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

fun Voucher.isUsable(now: Instant = Instant.now()): Boolean {
    if (!isActive || usedCount >= maxUses) return false
    val expiry = parseInstant(expiresAt)
    return expiry == null || expiry.isAfter(now)
}

/** Mirrors the web dashboard, which marks overdue pending transactions as expired. */
fun Transaction.effectiveStatus(now: Instant = Instant.now()): String {
    if (status != "pending") return status
    val expiry = parseInstant(expiresAt)
    return if (expiry != null && !expiry.isAfter(now)) "expired" else status
}

data class DailyRevenue(
    val date: LocalDate,
    val total: Long = 0,
    val count: Int = 0,
    val session: Long = 0,
    val reprint: Long = 0,
)

fun dailyRevenue(paid: List<Transaction>, today: LocalDate, days: Int = 30): List<DailyRevenue> {
    val byDay = paid.mapNotNull { tx -> parseInstant(tx.paidAt)?.let { wibDate(it) to tx } }
        .groupBy({ it.first }, { it.second })
    return (days - 1 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        val txs = byDay[date].orEmpty()
        val total = txs.sumOf { it.amountIdr }
        val reprint = txs.filter { it.isReprint }.sumOf { it.amountIdr }
        DailyRevenue(date, total, txs.size, total - reprint, reprint)
    }
}
