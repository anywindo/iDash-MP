package space.arwndoprtma.ibooth.dash.bridge

import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.editor.canvasPreset
import space.arwndoprtma.ibooth.dash.ui.*

internal fun badge(text: String, tone: Tone) = jsonOf("text" to text, "tone" to tone.key())

/** Pre-formatted, localized records for native hosts. */
internal class Views(private val t: Strings, private val names: Map<String, String>, private val threshold: Int) {
    fun option(d: KioskDevice) = jsonOf("id" to d.id, "label" to d.name)
    private fun options(list: List<KioskDevice>) = list.map(::option)

    fun tenant(x: Tenant) = jsonOf(
        "id" to x.id, "name" to x.merchantName, "price" to x.defaultPriceIdr, "reprintPrice" to x.reprintPriceIdr,
        "expiry" to x.qrisExpirySeconds, "alerts" to x.alertsEnabled, "webhook" to x.alertWebhookUrl.orEmpty(),
        "chatId" to x.alertTelegramChatId.orEmpty(), "threshold" to x.alertLowPaperThreshold,
    )

    fun device(d: KioskDevice, slim: Boolean = false): JsonObject {
        val hw = d.hardware
        val export = exportSettings(hw)
        val details = buildList {
            d.paperRemaining?.let { add(t("overview.sheetsApprox", "count" to it)) }
            if (d.isFreeEvent) add(t("overview.freeEvent"))
            if (d.maintenanceMode) add(t("overview.maintenance"))
        }.joinToString(" · ").ifEmpty { d.deviceId }
        return jsonOf(
            "id" to d.id, "deviceId" to d.deviceId, "name" to d.name, "online" to isDeviceOnline(d.lastSeenAt),
            "lastSeen" to t.lastSeen(d.lastSeenAt),
            "badges" to t.deviceBadges(d).map { badge(it.text, it.tone) },
            "camera" to badge(d.cameraStatus, hardwareTone(d.cameraStatus)),
            "printer" to badge(d.printerStatus, hardwareTone(d.printerStatus)),
            "paperRemaining" to d.paperRemaining, "paperCapacity" to d.paperCapacity, "printCount" to d.printCount,
            "lowPaper" to (d.paperRemaining?.let { it <= threshold } == true),
            "maintenance" to d.maintenanceMode, "maintenanceMessage" to d.maintenanceMessage.orEmpty(),
            "freeEvent" to d.isFreeEvent, "kioskActive" to d.kioskActive,
            "price" to d.priceOverrideIdr, "reprintPrice" to d.reprintPriceOverrideIdr,
            "hours" to d.operatingHoursEnabled, "open" to (d.openTime ?: "09:00"), "close" to (d.closeTime ?: "21:00"),
            "summary" to details,
            "meta" to listOfNotNull(
                d.osPlatform, d.appVersion?.let { "v$it" },
                d.diskFreeMb?.let { t("logs.disk", "value" to formatDiskMb(it)) },
                d.uptimeSeconds?.let { t("logs.uptime", "value" to t.uptime(it)) },
            ).joinToString(" · "),
            "platform" to (d.osPlatform ?: t("logs.desktopFallback")) + (d.appVersion?.let { " · v$it" } ?: ""),
            "disk" to formatDiskMb(d.diskFreeMb), "logUptime" to t.logUptime(d.uptimeSeconds),
            "cameraLabel" to hw.obj("cameraSettings").str("deviceLabel").ifEmpty { t("devices.systemDefault") },
            "printerName" to d.printerName.orEmpty(),
            "printerLabel" to hw.obj("printerSettings").str("deviceName").ifEmpty { d.printerName ?: t("devices.notSelected") },
            "exportSummary" to exportSummary(export),
            "hardware" to if (slim || d.hardwareConfig == null) EmptyJson else hw.with(
                "exportSettings" to export,
                "cameraTestedAt" to hw.obj("cameraTest").string("testedAt")?.let { formatWib(it, t.locale) },
            ),
            "templateCounts" to t("templates.deviceCounts", "local" to d.localTemplates.size, "managed" to d.localTemplates.count { it.managedByDash }),
        )
    }

    fun command(c: DeviceCommand): JsonObject {
        val status = c.displayStatus()
        val tone = when (status) { "acknowledged" -> Tone.Ok; "pending" -> Tone.Warn; else -> Tone.Neutral }
        val label = t.commandLabel(c)
        return jsonOf(
            "id" to c.id, "deviceId" to c.deviceId, "type" to c.type, "status" to c.status, "label" to label,
            "details" to t.commandDetails(c, names), "badge" to badge(t.orElse("overview.cmdStatus.$status", status), tone),
            "pending" to (status == "pending"),
            "kioskToggle" to (status == "pending" && c.type == "update_hardware_settings" && c.kioskActive != null),
            "search" to "$label\n${names[c.deviceId].orEmpty()}\n${c.note.orEmpty()}",
        )
    }

    fun tx(x: Transaction): JsonObject {
        val s = x.effectiveStatus()
        return jsonOf(
            "id" to x.id, "orderId" to x.orderId, "status" to x.status, "state" to s, "amountValue" to x.amountIdr,
            "createdValue" to (parseInstant(x.createdAt)?.millis ?: 0L),
            "amount" to formatIdr(x.amountIdr), "badge" to badge(t.txStatus(s), txTone(s)),
            "device" to t.deviceName(x.deviceId, names),
            "type" to t(if (x.isReprint) "overview.reprint" else "overview.session"),
            "typeDetail" to t(if (x.isReprint) "transactions.reprint" else "transactions.sessionBooth"),
            "time" to formatWib(x.paidAt ?: x.createdAt, t.locale),
            "providerId" to (x.providerTxId ?: "-"),
            "created" to formatWibFull(x.createdAt, t.locale),
            "paid" to formatWibFull(x.paidAt, t.locale),
            "expires" to formatWibFull(x.expiresAt, t.locale),
        )
    }

    fun transactions(all: List<Transaction>, devices: List<KioskDevice>): JsonObject {
        val counts = all.groupingBy { it.effectiveStatus() }.eachCount()
        return jsonOf(
            "items" to all.map(::tx), "devices" to options(devices), "total" to all.size,
            "statuses" to listOf("paid", "pending", "expired", "failed", "cancelled").map {
                mapOf("id" to it, "label" to "${t.txStatus(it)} (${counts[it] ?: 0})")
            },
        )
    }

    fun filtered(shown: List<Transaction>): JsonObject {
        val paid = shown.filter { it.status == "paid" }
        return jsonOf(
            "ids" to shown.map { it.id },
            "summary" to t("transactions.summary", "count" to shown.size, "paidCount" to paid.size, "amount" to formatIdr(paid.sumOf { it.amountIdr })),
        )
    }

    fun voucher(v: Voucher) = jsonOf(
        "id" to v.id, "code" to v.code, "active" to v.isActive, "discount" to t.discount(v),
        "usage" to t("overview.used", "used" to v.usedCount, "max" to v.maxUses),
        "details" to listOfNotNull(
            t("vouchers.used", "used" to v.usedCount, "max" to v.maxUses),
            v.deviceId?.let { names[it] ?: t("vouchers.specificMachine") } ?: t("vouchers.allMachinesLower"),
            v.expiresAt?.let { t("vouchers.exp", "date" to formatWib(it, t.locale)) },
        ).joinToString(" · "),
    )

    fun overview(data: Overview): JsonObject {
        val series = dailyRevenue(data.paid, data.today)
        val s = overviewSummary(data, threshold, t, series)
        fun stat(label: String, value: String, hint: String) = jsonOf("label" to t(label), "value" to value, "hint" to hint)
        val perDevice = data.paid.groupBy { it.deviceId }.map { (id, txs) -> Triple(id, txs.sumOf { it.amountIdr }, txs.size) }
            .sortedByDescending { it.second }
        val max = perDevice.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
        fun range(days: Int): JsonObject {
            val points = series.takeLast(days)
            val label = t("analytics.days$days")
            return jsonOf(
                "days" to days, "label" to label, "caption" to t("analytics.totalRevenue", "range" to label),
                "total" to formatIdr(points.sumOf { it.total }),
                "count" to "${t("analytics.successTx")}: ${points.sumOf { it.count }}",
                "split" to "${t("analytics.sessionVsReprint")}: ${formatIdr(points.sumOf { it.session })} / ${formatIdr(points.sumOf { it.reprint })}",
            )
        }
        return jsonOf(
            "stats" to listOf(
                stat("overview.revenueToday", formatIdr(s.revenue), s.revenueHint),
                stat("overview.devicesOnline", s.onlineValue, s.onlineHint),
                stat("overview.txToday", s.txValue, s.txHint),
                stat("overview.paperPrints", s.paperValue, s.paperHint),
            ),
            "ranges" to listOf(range(7), range(30)),
            "series" to series.map { p ->
                val label = formatDayMonth(p.date, t.locale)
                mapOf("id" to p.date.toString(), "time" to wibStart(p.date).millis + 43_200_000L, "session" to p.session, "reprint" to p.reprint,
                    "title" to t("analytics.dayTitle", "label" to label, "date" to p.date.toString(), "amount" to formatIdr(p.total), "count" to p.count))
            },
            "alerts" to s.alerts.map { mapOf("title" to it.title, "detail" to it.detail, "tone" to it.tone.key(), "payment" to it.payment) },
            "recent" to data.recent.map(::tx),
            "devices" to data.devices.take(5).map(::device),
            "perDevice" to perDevice.map { (id, total, count) ->
                mapOf("id" to id.orEmpty(), "name" to t.deviceName(id, names), "total" to formatIdr(total),
                    "share" to total.toDouble() / max, "count" to "${t("analytics.successTx")}: $count")
            },
            "vouchers" to s.vouchers.take(3).map(::voucher),
            "voucherFooter" to t("overview.voucherFooter", "active" to s.vouchers.size, "uses" to data.vouchers.sumOf { it.usedCount }),
            "commands" to data.commands.map(::command),
        )
    }

    fun outputs(list: List<SharedOutput>, devices: List<KioskDevice>): JsonObject = jsonOf(
        "total" to "${list.size}", "active" to "${list.count { it.isActive() }}", "size" to formatBytes(list.sumOf { it.totalSizeBytes }),
        "devices" to options(devices.sortedBy { it.name }),
        "items" to list.map { o ->
            val active = o.isActive()
            val media = listOfNotNull(
                o.stripUrl?.let { t("outputs.photoStrip") to it },
                o.liveVideoUrl?.let { t("outputs.liveVideo") to it },
                o.liveReelUrl?.let { t("outputs.liveReel") to it },
                o.loopGifUrl?.let { t("outputs.loopGif") to it },
            ) + o.photoUrls.mapIndexed { i, url -> t("outputs.photoN", "n" to i + 1) to url }
            jsonOf(
                "id" to o.id, "deviceId" to o.deviceId.orEmpty(), "name" to o.templateName, "sessionId" to o.sessionId,
                "device" to (names[o.deviceId] ?: t("outputs.deviceDeleted")), "active" to active,
                "media" to t.media(o), "size" to formatBytes(o.totalSizeBytes), "created" to formatWib(o.createdAt, t.locale),
                "badge" to badge(t.remaining(o), if (active) Tone.Ok else Tone.Neutral),
                "preview" to (if (active) o.previewUrl.orEmpty() else ""),
                "shareUrl" to (if (active) o.shareUrl else ""),
                "photos" to (if (active) o.photoUrls else emptyList()),
                "links" to media.filter { active && it.second.isNotBlank() }.map { mapOf("label" to it.first, "url" to it.second) },
            )
        },
    )

    fun logs(logs: List<UsageLog>, cmds: List<DeviceCommand>, devices: List<KioskDevice>) = jsonOf(
        "devices" to devices.map(::device),
        "commands" to cmds.map(::command),
        "types" to listOf("print", "online", "offline", "mode_change", "hardware_alert", "session", "heartbeat")
            .map { mapOf("id" to it, "label" to t(eventLabel(it).first)) },
        "logs" to logs.map { log ->
            val (label, tone) = eventLabel(log.eventType)
            val summary = t.usageSummary(log)
            val detail = t.usageDetail(log.metadata)
            val meta = "${t.deviceName(log.deviceId, names)} · ${formatWib(log.createdAt, t.locale)}"
            mapOf(
                "id" to log.id, "deviceId" to log.deviceId.orEmpty(), "type" to log.eventType, "summary" to summary,
                "details" to (if (detail.isEmpty()) meta else "$meta\n$detail"), "badge" to badge(t(label), tone),
                "search" to listOf(summary, log.summary, names[log.deviceId].orEmpty(), log.eventType).joinToString("\n"),
            )
        },
    )

    fun template(x: TemplateRecord, local: Boolean): JsonObject {
        val preset = t(canvasPreset(x.presetId).nameKey)
        val label = when {
            !local -> x.theme.ifEmpty { t("templates.generalTheme") }
            !x.isActive -> t("templates.inactive")
            x.syncMode == "all" -> t("templates.allKiosks")
            x.syncMode == "selected" -> t("templates.selectedKiosks", "count" to x.targetDeviceIds.size)
            else -> t("templates.draft")
        }
        return jsonOf(
            "id" to x.id, "name" to x.name, "presetId" to x.presetId, "local" to local,
            "width" to maxOf(100, x.width), "height" to maxOf(100, x.height),
            "background" to if (local) x.backgroundColor else "#ffffff", "frame" to x.frameImageUrl.orEmpty(),
            "slots" to x.slots.map { s -> listOf("x", "y", "width", "height", "radius").map { s.num(it) } },
            "badge" to badge(label, if (local && (!x.isActive || x.syncMode == "none")) Tone.Neutral else Tone.Accent),
            "details" to if (local) t("templates.slotTheme", "preset" to preset, "slots" to x.slots.size, "theme" to x.theme)
            else t("templates.slotOnly", "preset" to preset, "slots" to x.slots.size) +
                (x.usageCount?.let { " · " + t("templates.usageCount", "count" to it) } ?: ""),
            "search" to (listOf(x.name, x.theme) + x.tags).joinToString("\n"),
            "active" to x.isActive, "syncMode" to x.syncMode, "targets" to x.targetDeviceIds,
        )
    }
}
