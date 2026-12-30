package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.arwndoprtma.ibooth.dash.data.DailyRevenue
import space.arwndoprtma.ibooth.dash.data.*
import space.arwndoprtma.ibooth.dash.data.KioskDevice
import space.arwndoprtma.ibooth.dash.data.Overview
import space.arwndoprtma.ibooth.dash.data.Transaction
import space.arwndoprtma.ibooth.dash.data.Voucher
import space.arwndoprtma.ibooth.dash.data.dailyRevenue
import space.arwndoprtma.ibooth.dash.data.effectiveStatus
import space.arwndoprtma.ibooth.dash.data.formatIdr
import space.arwndoprtma.ibooth.dash.data.formatWib
import space.arwndoprtma.ibooth.dash.data.isDeviceOnline
import space.arwndoprtma.ibooth.dash.data.isHardwareIssue
import space.arwndoprtma.ibooth.dash.data.isUsable
import space.arwndoprtma.ibooth.dash.data.parseInstant
import space.arwndoprtma.ibooth.dash.data.wibDate
import kotlin.math.roundToInt

@Composable
fun TransactionRow(tx: Transaction, devices: Map<String, String>, onClick: (() -> Unit)? = null) {
    val t = LocalStrings.current
    val status = tx.effectiveStatus()
    val type = t(if (tx.isReprint) "overview.reprint" else "overview.session")
    ItemRow(
        tx.orderId,
        "${t.deviceName(tx.deviceId, devices)} · $type · ${formatWib(tx.paidAt ?: tx.createdAt, t.locale)}",
        onClick = onClick,
    ) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(formatIdr(tx.amountIdr), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Pill(t.txStatus(status), txTone(status))
        }
    }
}

@Composable
fun CommandRow(cmd: DeviceCommand, devices: Map<String, String>, onCancel: (() -> Unit)? = null) {
    val t = LocalStrings.current
    val status = cmd.displayStatus()
    val tone = when (status) {
        "acknowledged" -> Tone.Ok
        "pending" -> Tone.Warn
        else -> Tone.Neutral
    }
    val details = t.commandDetails(cmd, devices)
    ItemRow(t.commandLabel(cmd), details, icon = Icons.Outlined.Terminal) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
            Pill(t.orElse("overview.cmdStatus.$status", status), tone)
            if (onCancel != null && status == "pending") {
                androidx.compose.material3.TextButton(onClick = onCancel) { Text(t("devices.cancel")) }
            }
        }
    }
}

fun AppViewModel.cancelCommand(cmd: DeviceCommand) = run { client.cancelCommand(cmd, strings) }

@Composable
fun OverviewScreen(vm: AppViewModel, nav: Navigator) {
    Loadable(vm, pollMillis = 60_000, live = setOf("transactions"), load = vm.repo::overview) { data -> OverviewContent(vm, nav, data) }
}

@Composable
private fun OverviewContent(vm: AppViewModel, nav: Navigator, data: Overview) {
    val t = LocalStrings.current
    val tenant = vm.ready.tenant
    val devices = data.devices
    val names = remember(devices) { devices.associate { it.id to it.name } }
    val series = remember(data) { dailyRevenue(data.paid, data.today) }
    val summary = remember(data, t, tenant.alertLowPaperThreshold) { overviewSummary(data, tenant.alertLowPaperThreshold, t) }
    val revenue = summary.revenue
    val revenueHint = summary.revenueHint
    val vouchers = summary.vouchers
    val width = LocalLayout.current.width
    val stats: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> StatCard(t("overview.revenueToday"), formatIdr(revenue), revenueHint, Icons.Outlined.AccountBalanceWallet, m) { nav.tab(Tab.Transactions) } },
        { m -> StatCard(t("overview.devicesOnline"), summary.onlineValue, summary.onlineHint, Icons.Outlined.Devices, m) { nav.tab(Tab.Devices) } },
        { m ->
            StatCard(
                t("overview.txToday"),
                summary.txValue,
                summary.txHint,
                Icons.AutoMirrored.Outlined.ReceiptLong,
                m,
            ) { nav.tab(Tab.Transactions) }
        },
        { m ->
            StatCard(
                t("overview.paperPrints"),
                summary.paperValue,
                summary.paperHint,
                Icons.Outlined.Print,
                m,
            ) { nav.tab(Tab.Devices) }
        },
    )
    val statRows = when {
        width >= 1100.dp -> listOf(stats)
        width >= 600.dp -> stats.chunked(2)
        else -> listOf(stats.subList(0, 1), stats.subList(1, 3), stats.subList(3, 4))
    }

    ScreenList(ListStyle.Columns) {
        statRows.forEach { row ->
            item(full = true) {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(if (width >= 600.dp) 16.dp else 12.dp)) {
                    row.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
        item { RevenueChart(series) }
        item { AlertsSection(summary.alerts, nav) }
        item {
            Section(t("overview.recentTx"), t("overview.viewAll"), { nav.tab(Tab.Transactions) }) {
                if (data.recent.isEmpty()) ItemRow(t("overview.noTx"), t("overview.noTxDesc"))
                data.recent.forEachIndexed { i, tx ->
                    if (i > 0) Divider()
                    TransactionRow(tx, names)
                }
            }
        }
        item {
            Section(t("overview.deviceStatus"), t("overview.manageAll"), { nav.tab(Tab.Devices) }) {
                if (devices.isEmpty()) ItemRow(t("overview.noKiosk"), t("overview.noKioskDesc"))
                devices.take(5).forEachIndexed { i, d ->
                    if (i > 0) Divider()
                    val online = isDeviceOnline(d.lastSeenAt)
                    val details = buildList {
                        d.paperRemaining?.let { add(t("overview.sheetsApprox", "count" to it)) }
                        if (d.isFreeEvent) add(t("overview.freeEvent"))
                        if (d.maintenanceMode) add(t("overview.maintenance"))
                    }.joinToString(" · ").ifEmpty { d.deviceId }
                    ItemRow(d.name, details, onClick = { nav.open(Route.Device(d.id)) }, leading = { Dot(if (online) Tone.Ok else Tone.Neutral) }) {
                        Pill(t(if (online) "overview.online" else "overview.offline"), if (online) Tone.Ok else Tone.Neutral)
                    }
                }
            }
        }
        if (data.paid.isNotEmpty()) item {
            val perDevice = data.paid.groupBy { it.deviceId }.map { (id, txs) -> Triple(id, txs.sumOf { it.amountIdr }, txs.size) }
                .sortedByDescending { it.second }
            val max = perDevice.first().second.coerceAtLeast(1)
            Section(t("analytics.perDevice"), footer = t("analytics.perDeviceDesc")) {
                perDevice.forEachIndexed { i, (id, total, count) ->
                    if (i > 0) Divider()
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(t.deviceName(id, names), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(formatIdr(total), fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(progress = { total.toFloat() / max }, modifier = Modifier.fillMaxWidth())
                        Muted("${t("analytics.successTx")}: $count")
                    }
                }
            }
        }
        item {
            Section(
                t("overview.activeVouchers"),
                t("overview.manage"),
                { nav.open(Route.Vouchers) },
                footer = t("overview.voucherFooter", "active" to vouchers.size, "uses" to data.vouchers.sumOf { it.usedCount }),
            ) {
                if (vouchers.isEmpty()) ItemRow(t("overview.noVoucher"), t("overview.noVoucherDesc"), Icons.Outlined.ConfirmationNumber, onClick = { nav.open(Route.Vouchers) }, chevron = true)
                vouchers.take(3).forEachIndexed { i, v ->
                    if (i > 0) Divider()
                    ItemRow(v.code, t.discount(v), Icons.Outlined.ConfirmationNumber, Tone.Accent) {
                        Muted(t("overview.used", "used" to v.usedCount, "max" to v.maxUses))
                    }
                }
            }
        }
        item {
            Section(t("overview.recentCommands"), t("overview.openLogs"), { nav.open(Route.Logs) }) {
                if (data.commands.isEmpty()) ItemRow(t("overview.noCommands"), t("overview.noCommandsDesc"), Icons.Outlined.Terminal)
                data.commands.forEachIndexed { i, cmd ->
                    if (i > 0) Divider()
                    CommandRow(cmd, names)
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, hint: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier, onClick) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Muted(label, Modifier.weight(1f))
                Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Muted(hint)
        }
    }
}

@Composable
private fun RevenueChart(series: List<DailyRevenue>) {
    val t = LocalStrings.current
    var range by rememberSaveable { mutableIntStateOf(7) }
    var selected by remember(range) { mutableStateOf<Int?>(null) }
    val points = series.takeLast(range)
    val max = points.maxOf { it.total }.coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val label = t(if (range == 7) "analytics.days7" else "analytics.days30")

    Section(t("analytics.title")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Chips(listOf(7 to t("analytics.days7"), 30 to t("analytics.days30")), range) { range = it }
            Muted(t("analytics.totalRevenue", "range" to label))
            Text(formatIdr(points.sumOf { it.total }), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Muted("${t("analytics.successTx")}: ${points.sumOf { it.count }}")
            Muted("${t("analytics.sessionVsReprint")}: ${formatIdr(points.sumOf { it.session })} / ${formatIdr(points.sumOf { it.reprint })}")
            Canvas(
                Modifier.fillMaxWidth().height(if (LocalLayout.current.medium) 180.dp else 140.dp)
                    .pointerInput(points.size) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                if (e.type == PointerEventType.Move && e.changes.first().type == PointerType.Mouse) {
                                    selected = (e.changes.first().position.x / size.width * points.size).toInt().coerceIn(points.indices)
                                }
                            }
                        }
                    }
                    .pointerInput(points.size) {
                    detectTapGestures { offset -> selected = (offset.x / size.width * points.size).toInt().coerceIn(points.indices) }
                },
            ) {
                val slot = size.width / points.size
                val bar = slot * 0.7f
                points.forEachIndexed { i, p ->
                    val x = i * slot + (slot - bar) / 2
                    val h = if (p.total == 0L) 3.dp.toPx() else maxOf(3.dp.toPx(), size.height * p.total / max)
                    val color = when {
                        p.total == 0L -> track
                        selected == null || selected == i -> primary
                        else -> primary.copy(alpha = 0.35f)
                    }
                    drawRoundRect(color, Offset(x, size.height - h), Size(bar, h), CornerRadius(3.dp.toPx()))
                }
            }
            val picked = selected?.let { points.getOrNull(it) }
            if (picked != null) {
                Text(
                    t("analytics.dayTitle", "label" to formatDayMonth(picked.date, t.locale), "date" to picked.date.toString(), "amount" to formatIdr(picked.total), "count" to picked.count),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                Row {
                    Muted(formatDayMonth(points.first().date, t.locale), Modifier.weight(1f))
                    Muted(formatDayMonth(points.last().date, t.locale))
                }
            }
        }
    }
}

@Composable
private fun AlertsSection(alerts: List<OverviewAlert>, nav: Navigator) {
    val t = LocalStrings.current
    Section(t("overview.alertsTitle")) {
        if (alerts.isEmpty()) ItemRow(t("overview.allClear"), t("overview.allClearDesc"), Icons.Outlined.CheckCircle, Tone.Ok)
        alerts.forEachIndexed { i, a ->
            if (i > 0) Divider()
            ItemRow(a.title, a.detail, Icons.Outlined.WarningAmber, a.tone, onClick = { if (a.payment) nav.open(Route.Payment) else nav.tab(Tab.Devices) }, chevron = true)
        }
    }
}
