package space.arwndoprtma.ibooth.dash.ui

import kotlinx.serialization.json.*
import space.arwndoprtma.ibooth.dash.data.*
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

enum class Tone { Neutral, Ok, Warn, Err, Accent }

fun formatDecimal(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else fixed(value, 2).trimEnd('0').trimEnd('.')

fun Strings.lastSeen(value: String?): String {
    val seen = parseInstant(value) ?: return this("devices.neverHeartbeat")
    val seconds = (nowMillis() - seen.millis) / 1000
    val minutes = seconds / 60
    return when {
        seconds < 45 -> this("devices.justNow")
        minutes < 60 -> this("devices.minsAgo", "count" to minutes)
        minutes < 24 * 60 -> this("devices.hoursAgo", "count" to minutes / 60)
        else -> formatWib(value, locale)
    }
}

fun Strings.uptime(seconds: Long): String {
    val days = seconds / 86_400
    val hours = seconds % 86_400 / 3600
    val mins = seconds % 3600 / 60
    return when {
        days > 0 && hours == 0L -> this("devices.uptimeDay", "days" to days)
        days > 0 -> this("devices.uptimeDayHour", "days" to days, "hours" to hours)
        hours > 0 && mins == 0L -> this("devices.uptimeHour", "hours" to hours)
        hours > 0 -> this("devices.uptimeHourMin", "hours" to hours, "mins" to mins)
        mins > 0 -> this("devices.uptimeMin", "count" to mins)
        else -> this("devices.uptimeSec", "count" to seconds)
    }
}

fun hardwareTone(status: String): Tone = when (status.trim().lowercase()) {
    "ready", "ok", "connected" -> Tone.Ok
    "error", "offline", "disconnected", "missing", "busy" -> Tone.Err
    else -> Tone.Neutral
}

val DefaultExport = jsonOf(
    "format" to "png", "ppi" to 300, "colorMode" to "rgb", "includeBleed" to false, "bleed" to 2, "bleedColor" to "#ffffff",
)

fun exportSettings(hardware: JsonObject) = DefaultExport.with(hardware.obj("exportSettings"))

fun exportSummary(e: JsonObject): String = buildList {
    add(e.str("format", "png").uppercase())
    add("${e.int("ppi", 300)} PPI")
    add(if (e.str("colorMode") == "cmyk") "CMYK" else "RGB")
    if (e.bool("includeBleed")) add("Bleed ${formatDecimal(e.num("bleed"))}mm")
}.joinToString(" · ")

private fun Strings.hardwareLabel(slices: Set<String>, kioskActive: Boolean?): String = when (slices.singleOrNull()) {
    "brandingOptions" -> this("devices.cmdUpdateBranding")
    "kioskOptions" -> when (kioskActive) {
        true -> this("devices.cmdEnterKioskMode")
        false -> this("devices.cmdExitKioskMode")
        null -> this("devices.cmdUpdateKioskMode")
    }
    "exportSettings" -> this("devices.cmdUpdateExport")
    "cameraSettings" -> this("devices.cmdUpdateCamera")
    "printerSettings" -> this("devices.cmdUpdatePrinter")
    else -> this("devices.cmdUpdateHardware")
}

private fun Strings.label(type: String, count: Int, minutes: Int, hardware: () -> String): String = when (type) {
    "grant_free_session" -> this("devices.cmdFreeSessions", "count" to maxOf(1, count))
    "reset_to_idle" -> this("devices.cmdResetScreen")
    "test_print" -> this("devices.cmdTestPrint")
    "reprint_last" -> this("devices.cmdReprintLast")
    "test_camera" -> this("devices.cmdTestCamera")
    "reload_ui" -> this("devices.cmdReloadUi")
    "restart_app" -> this("devices.cmdRestartApp")
    "unlock_settings" -> this("devices.cmdUnlockSettings", "mins" to maxOf(1, minutes))
    "force_logout" -> this("devices.cmdForceLogout")
    "update_hardware_settings" -> hardware()
    "sync_local_templates" -> this("devices.cmdSyncTemplates")
    else -> command(type)
}

fun Strings.commandLabel(type: String, payload: JsonObject): String =
    label(type, payload.int("count", 1), payload.int("minutes", 5)) {
        val keys = setOf("cameraSettings", "printerSettings", "exportSettings", "kioskOptions", "brandingOptions")
        hardwareLabel(keys.filter(payload::has).toSet(), payload.obj("kioskOptions")["kioskActive"].asBool())
    }

fun Strings.commandLabel(cmd: DeviceCommand): String =
    label(cmd.type, cmd.count.asDouble()?.toInt() ?: 1, cmd.minutes.asDouble()?.toInt() ?: 5) {
        val slices = buildSet {
            if (cmd.kioskSlice != null) add("kioskOptions")
            if (cmd.brandingSlice != null) add("brandingOptions")
            if (cmd.cameraSlice != null) add("cameraSettings")
            if (cmd.printerSlice != null) add("printerSettings")
            if (cmd.exportSlice != null) add("exportSettings")
        }
        hardwareLabel(slices, cmd.kioskActive)
    }

fun Strings.deviceName(id: String?, devices: Map<String, String>): String =
    if (id == null) this("overview.unboundDevice") else devices[id] ?: this("overview.kioskFallback")

fun Strings.txStatus(status: String): String = orElse("transactions.status" + status.replaceFirstChar(Char::uppercase), status)

fun txTone(status: String) = when (status) {
    "paid" -> Tone.Ok
    "pending" -> Tone.Warn
    "failed", "cancelled" -> Tone.Err
    else -> Tone.Neutral
}

fun Strings.command(type: String) = orElse("overview.cmd.$type", type)

fun Strings.discount(v: Voucher): String = when (v.discountType) {
    "free" -> this("vouchers.freeFull")
    "percent" -> this("vouchers.discountPercent", "value" to v.discountValue)
    else -> this("vouchers.discountFixed", "value" to formatIdr(v.discountValue))
}

fun Strings.transactionsCsv(txs: List<Transaction>, names: Map<String, String>): String {
    val header = listOf(
        "Order ID", this("transactions.csvType"), this("transactions.csvDevice"), this("transactions.csvAmount"),
        this("transactions.csvStatus"), "Provider TX ID", this("transactions.csvCreated"), this("transactions.csvPaid"),
        this("transactions.csvExpires"),
    )
    val rows = txs.map { tx ->
        listOf(
            tx.orderId,
            this(if (tx.isReprint) "transactions.reprint" else "transactions.session"),
            tx.deviceId?.let { names[it] ?: this("transactions.kioskFallback") } ?: this("transactions.unboundDevice"),
            tx.amountIdr,
            tx.effectiveStatus(),
            tx.providerTxId.orEmpty(),
            formatWibFull(tx.createdAt, locale),
            formatWibFull(tx.paidAt, locale),
            formatWibFull(tx.expiresAt, locale),
        )
    }
    return "\uFEFF" + (listOf(header) + rows).joinToString("\r\n") { row -> row.joinToString(",") { csvEscape(it) } }
}

fun SharedOutput.isActive(now: Instant = Instant.now()) = parseInstant(expiresAt)?.isAfter(now) == true

fun Strings.remaining(o: SharedOutput): String {
    val mins = parseInstant(o.expiresAt)?.let { (it.millis - nowMillis()) / 60_000 } ?: 0
    return when {
        !o.isActive() -> this("outputs.expired")
        mins >= 60 -> this("outputs.remainingHours", "hours" to mins / 60, "mins" to mins % 60)
        else -> this("outputs.remainingMins", "mins" to maxOf(1, mins))
    }
}

fun Strings.media(o: SharedOutput): String = buildList {
    if (!o.liveVideoUrl.isNullOrBlank()) add("Live")
    if (!o.liveReelUrl.isNullOrBlank()) add("Reel")
    if (!o.loopGifUrl.isNullOrBlank()) add("GIF")
    if (o.photoUrls.isNotEmpty()) add(this@media("outputs.photosCount", "count" to o.photoUrls.size))
}.joinToString(" · ").ifEmpty { this("outputs.strip") }

@OptIn(ExperimentalUuidApi::class)
fun randomVoucherCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    // Random UUIDs come from a secure generator; bytes 6 and 8 hold version bits, so skip them.
    val bytes = Uuid.random().toByteArray().filterIndexed { i, _ -> i != 6 && i != 8 }
    return "IB-" + (0 until 8).joinToString("") { chars[bytes[it].toInt() and 31].toString() }
}

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true
private fun JsonObject.text(key: String): String? = string(key)?.trim()?.takeIf { it.isNotEmpty() }

fun Strings.usageSummary(log: UsageLog): String {
    val m = log.metadata
    val key = m.text("summaryKey") ?: return log.summary
    val device = m.text("deviceName") ?: this("logs.kioskFallback")
    val prints = m.long("printCount") ?: 0
    val reasons = listOfNotNull(
        m.text("cameraStatus")?.takeIf { m.flag("cameraChanged") }?.let { this("logs.reasonCamera", "status" to it) },
        m.text("printerStatus")?.takeIf { m.flag("printerChanged") }?.let { this("logs.reasonPrinter", "status" to it) },
        m.long("diskFreeMb")?.takeIf { m.flag("diskChanged") }?.let { this("logs.reasonDisk", "value" to it) },
    ).joinToString(", ").ifEmpty { log.summary }
    val order = m.text("orderId") ?: "-"
    return when (key) {
        "online" -> this("logs.summaryOnline", "device" to device)
        "offline" -> this("logs.summaryOffline", "device" to device)
        "print" -> this("logs.summaryPrint", "count" to (m.long("printDelta") ?: 1), "total" to prints)
        "paperCounter" -> this("logs.summaryPaperCounter", "printCount" to prints, "paperCapacity" to (m.long("paperCapacity") ?: 0))
        "heartbeat" -> m.long("paperRemaining")?.let { this("logs.summaryHeartbeatPaper", "prints" to prints, "paper" to it) }
            ?: this("logs.summaryHeartbeat", "prints" to prints)
        "hardwareAlert" -> this("logs.summaryHardwareAlert", "reasons" to reasons)
        "hardwareRecovered" -> this("logs.summaryHardwareRecovered", "reasons" to reasons)
        "modeEvent" -> this("logs.summaryModeEvent", "device" to device)
        "modePaid" -> this("logs.summaryModePaid", "device" to device)
        "maintenanceOn" -> this("logs.summaryMaintenanceOn", "device" to device)
        "maintenanceOff" -> this("logs.summaryMaintenanceOff", "device" to device)
        "sessionCompleted" -> this("logs.summarySessionCompleted", "template" to (m.text("templateName") ?: this("logs.unknownTemplate")))
        "sessionPaid" -> this("logs.summarySessionPaid", "orderId" to order)
        "reprintPaid" -> this("logs.summaryReprintPaid", "orderId" to order)
        "voucherRedeemed" -> this("logs.summaryVoucherRedeemed", "code" to (m.text("voucherCode") ?: "-"))
        "sessionStarted" -> this("logs.summarySessionStarted", "device" to device)
        else -> log.summary
    }
}

fun eventLabel(type: String) = when (type) {
    "print" -> "logs.eventPrint" to Tone.Accent
    "online" -> "logs.eventOnline" to Tone.Ok
    "offline" -> "logs.eventOffline" to Tone.Neutral
    "mode_change" -> "logs.eventMode" to Tone.Warn
    "hardware_alert" -> "logs.eventAlert" to Tone.Err
    "session" -> "logs.eventSession" to Tone.Accent
    else -> "logs.eventSnapshot" to Tone.Neutral
}

fun Strings.logUptime(seconds: Long?): String {
    if (seconds == null || seconds < 0) return "-"
    val hrs = seconds / 3600
    val mins = seconds % 3600 / 60
    return if (hrs > 0) this("logs.uptimeHourMin", "hrs" to hrs, "mins" to mins) else this("logs.uptimeMin", "mins" to mins)
}

fun Strings.usageDetail(m: JsonObject): String = buildList {
    m.long("diskFreeMb")?.let { add(this@usageDetail("logs.disk", "value" to formatDiskMb(it))) }
    m.long("uptimeSeconds")?.let { add(this@usageDetail("logs.uptime", "value" to logUptime(it))) }
    listOf("printerName", "templateName", "orderId", "voucherCode").forEach { k -> m.text(k)?.let(::add) }
}.joinToString(" · ")

fun duplicatePayload(r: TemplateRecord, name: String) = jsonOf(
    "name" to name, "description" to r.description, "preset_id" to r.presetId, "dpi" to r.dpi, "width" to r.width,
    "height" to r.height, "bleed" to r.bleed, "background_color" to r.backgroundColor, "slots" to r.slots,
    "layers" to r.layers, "frame_image_url" to r.frameImageUrl, "tags" to r.tags, "theme" to r.theme,
    "color_style" to r.colorStyle, "is_active" to r.isActive, "sync_mode" to r.syncMode, "target_device_ids" to r.targetDeviceIds,
)

data class RemoteCommand(val type: String, val title: String, val desc: String)

val RemoteCommands = listOf(
    RemoteCommand("grant_free_session", "confirmFreeTitle", "confirmFreeDesc"),
    RemoteCommand("reprint_last", "confirmReprintLastTitle", "confirmReprintLastDesc"),
    RemoteCommand("test_print", "confirmTestPrintTitle", "confirmTestPrintDesc"),
    RemoteCommand("reset_to_idle", "confirmResetTitle", "confirmResetDesc"),
    RemoteCommand("unlock_settings", "confirmUnlockTitle", "confirmUnlockDesc"),
    RemoteCommand("reload_ui", "confirmReloadTitle", "confirmReloadDesc"),
    RemoteCommand("restart_app", "confirmRestartTitle", "confirmRestartDesc"),
    RemoteCommand("force_logout", "confirmLogoutTitle", "confirmLogoutDesc"),
)

data class Badge(val text: String, val tone: Tone = Tone.Neutral)

fun Strings.deviceBadges(d: KioskDevice): List<Badge> {
    val t = this
    val online = isDeviceOnline(d.lastSeenAt)
    return buildList {
        fun pill(text: String, tone: Tone = Tone.Neutral) { add(Badge(text, tone)) }
        pill(t(if (online) "devices.statusOnline" else "devices.statusOffline"), if (online) Tone.Ok else Tone.Neutral)
        val days = parseInstant(d.licenseExpiresAt)?.let { ceil((it.millis - nowMillis()) / 86_400_000.0).toLong() }
        when {
            d.licenseStatus == "suspended" -> pill(t("devices.licenseSuspended"), Tone.Err)
            d.licenseStatus != "active" || (days != null && days <= 0) -> pill(t("devices.licenseExpired"), Tone.Err)
            days != null && days <= 7 -> pill(t("devices.licenseDaysLeft", "days" to days), Tone.Warn)
            else -> pill(t("devices.licensed"), Tone.Accent)
        }
        if (d.kioskActive) pill(t("nav.items.kioskShort"), Tone.Ok)
        if (d.maintenanceMode) pill(t("devices.maintenanceBadge"), Tone.Warn)
        else if (!isWithinOperatingHours(d)) pill(t("devices.closedSchedule"), Tone.Warn)
        if (d.isFreeEvent) pill(t("overview.freeEvent"), Tone.Accent)
        d.priceOverrideIdr?.let { pill(t("devices.priceOverride", "amount" to formatIdr(it))) }
    }
}

fun DeviceCommand.displayStatus() = if (status == "pending" && !isPending()) "expired" else status

fun Strings.commandDetails(cmd: DeviceCommand, devices: Map<String, String>): String = buildList {
    cmd.note?.takeIf { it.isNotBlank() }?.let { add("“$it”") }
    add("${deviceName(cmd.deviceId, devices)} · ${formatWib(cmd.createdAt, locale)}")
    cmd.acknowledgedAt?.let { add("${this@commandDetails("logs.colAcked")}: ${formatWib(it, locale)}") }
}.joinToString("\n")

suspend fun DashClient.cancelCommand(cmd: DeviceCommand, strings: Strings): String {
    val name = strings.commandLabel(cmd)
    val result = try {
        api("DELETE", "/api/devices/commands/${cmd.id}")
    } catch (e: ApiException) {
        if (e.status == 404) return strings("devices.commandInactive")
        throw e
    }
    if (result.bool("alreadyResolved")) {
        val resolved = result.obj("command").str("status")
        return strings(if (resolved == "acknowledged") "devices.commandAcknowledged" else "devices.commandExpiredToast", "command" to name)
    }
    return strings("devices.commandCancelled", "command" to name)
}

fun describeError(e: Throwable, strings: Strings, signedIn: Boolean): String = when (e) {
    is NetworkException -> strings("mobile.networkError")
    is ApiException -> if (e.status == 401 && signedIn) strings("mobile.apiUnauthorized") else localizeError(strings, e.message.orEmpty())
    else -> e.message ?: strings("devices.genericError")
}

fun localizeError(strings: Strings, error: String): String {
    TemplateErrors[error]?.let { return strings(it) }
    Regex("^Slot #(\\d+) tidak valid\\.$").find(error)?.let { return strings("editor.validation.invalidSlot", "n" to it.groupValues[1]) }
    Regex("^Dimensi slot #(\\d+) tidak valid\\.$").find(error)?.let { return strings("editor.validation.invalidSlotDimensions", "n" to it.groupValues[1]) }
    if (error.startsWith("editor.") || error.startsWith("mobile.")) return strings(error)
    return error
}

private val TemplateErrors = mapOf(
    "Payload template harus berupa objek JSON." to "editor.validation.payloadObject",
    "Template harus memiliki minimal 1 slot foto." to "editor.validation.minSlots",
    "Maksimal 24 slot foto per template." to "editor.validation.maxSlots",
    "Maksimal 120 layer per template." to "editor.validation.maxLayers",
    "Ukuran data layer melebihi batas 1.5 MB." to "editor.validation.layersTooLarge",
    "URL atau data frameImage tidak valid." to "editor.validation.invalidFrame",
    "sync_mode harus bernilai all, selected, atau none." to "editor.validation.invalidSyncMode",
)

fun filterTransactions(txs: List<Transaction>, query: String, status: String, range: String, from: String, to: String, type: String, device: String): List<Transaction> {
    val now = Instant.now()
    val today = wibDate(now)
    val since = when (range) {
        "today" -> wibStart(today)
        "7d" -> wibStart(today.minusDays(6))
        "30d" -> wibStart(today.minusDays(29))
        "custom" -> from.takeIf { it.isNotEmpty() }?.let { wibStart(LocalDate.parse(it)) }
        else -> null
    }
    val until = if (range == "custom" && to.isNotEmpty()) wibStart(LocalDate.parse(to).plusDays(1)) else null
    val q = query.trim()
    return txs.filter { tx ->
        val created = parseInstant(tx.createdAt)
        (q.isEmpty() || tx.orderId.contains(q, true) || tx.providerTxId?.contains(q, true) == true) &&
            (status == "all" || tx.effectiveStatus(now) == status) &&
            (type == "all" || tx.type == type) &&
            (device == "all" || (device == "unbound" && tx.deviceId == null) || tx.deviceId == device) &&
            (since == null || created?.isBefore(since) == false) &&
            (until == null || created?.isBefore(until) == true)
    }
}

data class OverviewAlert(val title: String, val detail: String, val tone: Tone, val payment: Boolean = false)

class OverviewSummary(
    val revenue: Long,
    val revenueHint: String,
    val onlineValue: String,
    val onlineHint: String,
    val txValue: String,
    val txHint: String,
    val paperValue: String,
    val paperHint: String,
    val vouchers: List<Voucher>,
    val alerts: List<OverviewAlert>,
)

fun overviewSummary(data: Overview, lowPaperThreshold: Int, t: Strings, series: List<DailyRevenue> = dailyRevenue(data.paid, data.today)): OverviewSummary {
    val devices = data.devices
    val today = data.paid.filter { tx -> parseInstant(tx.paidAt)?.let(::wibDate) == data.today }
    val revenue = today.sumOf { it.amountIdr }
    val reprints = today.count { it.isReprint }
    val offline = devices.filter { !isDeviceOnline(it.lastSeenAt) }
    val capacity = devices.sumOf { maxOf(0, it.paperCapacity) }
    val prints = devices.sumOf { maxOf(0, it.printCount) }
    val remaining = devices.sumOf { it.paperRemaining ?: 0 }
    val lowPaper = devices.filter { it.paperCapacity > 0 && it.paperCapacity - it.printCount <= lowPaperThreshold }
    val yesterday = series[series.size - 2].total
    val revenueHint = when {
        yesterday > 0 -> {
            val pct = ((revenue - yesterday) * 100.0 / yesterday).roundToInt()
            t("overview.vsYesterday", "pct" to if (pct >= 0) "+$pct" else "$pct")
        }
        today.isNotEmpty() -> t("overview.avgTicket", "amount" to formatIdr(revenue / today.size))
        else -> t("overview.paidStatus")
    }
    val vouchers = data.vouchers.filter { it.isUsable() }

    val onlineHint = when {
        devices.isEmpty() -> t("overview.noDevices")
        offline.isEmpty() -> t("overview.allOnline")
        else -> t("overview.offlineCount", "count" to offline.size)
    }
    val alerts = buildList {
        if (data.payment?.isEnabled == false) {
            add(OverviewAlert(t("overview.midtransOff"), t("overview.midtransOffDesc"), Tone.Warn, payment = true))
        }
        if (offline.isNotEmpty()) add(OverviewAlert(t("overview.offlineCount", "count" to offline.size), offline.joinToString { it.name }, Tone.Warn))
        val hardware = devices.filter { isDeviceOnline(it.lastSeenAt) && (isHardwareIssue(it.cameraStatus) || isHardwareIssue(it.printerStatus)) }
        if (hardware.isNotEmpty()) add(OverviewAlert(t("overview.hardwareIssue"), hardware.joinToString {
            t("overview.hardwareDetail", "name" to it.name, "camera" to it.cameraStatus, "printer" to it.printerStatus)
        }, Tone.Err))
        val maintenance = devices.filter { it.maintenanceMode }
        if (maintenance.isNotEmpty()) add(OverviewAlert(t("overview.maintenanceCount", "count" to maintenance.size), maintenance.joinToString { it.name }, Tone.Warn))
        val unlicensed = devices.filter { it.licenseStatus != "active" }
        if (unlicensed.isNotEmpty()) add(OverviewAlert(t("overview.inactiveLicense", "count" to unlicensed.size), unlicensed.joinToString { it.name }, Tone.Err))
        if (lowPaper.isNotEmpty()) add(OverviewAlert(t("overview.lowPaper"), lowPaper.joinToString {
            t("overview.lowPaperDetail", "name" to it.name, "count" to (it.paperRemaining ?: 0))
        }, Tone.Warn))
        val lowDisk = devices.filter { (it.diskFreeMb ?: Long.MAX_VALUE) < 1024 }
        if (lowDisk.isNotEmpty()) add(OverviewAlert(t("overview.lowDisk"), lowDisk.joinToString {
            t("overview.diskLeft", "name" to it.name, "mb" to (it.diskFreeMb ?: 0))
        }, Tone.Err))
    }

    return OverviewSummary(
        revenue, revenueHint, "${devices.size - offline.size} / ${devices.size}", onlineHint,
        "${today.size}", t("overview.sessionReprint", "sessions" to today.size - reprints, "reprints" to reprints),
        if (capacity > 0) t("overview.sheetsApprox", "count" to remaining) else "$prints",
        if (capacity > 0) t(
            "overview.printSummary",
            "prints" to prints,
            "rest" to if (lowPaper.isNotEmpty()) t("overview.needsRefill", "count" to lowPaper.size) else t("overview.paperSafe"),
        ) else t("overview.totalPrinted"),
        vouchers, alerts,
    )
}
