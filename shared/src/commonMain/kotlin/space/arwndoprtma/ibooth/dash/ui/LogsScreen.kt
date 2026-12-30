package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import space.arwndoprtma.ibooth.dash.data.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import space.arwndoprtma.ibooth.dash.data.formatWib
import space.arwndoprtma.ibooth.dash.data.string

@Composable
fun LogsScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    var tab by rememberSaveable { mutableStateOf("usage") }
    var query by rememberSaveable { mutableStateOf("") }
    var device by rememberSaveable { mutableStateOf("all") }
    var usageFilter by rememberSaveable { mutableStateOf("all") }
    var commandFilter by rememberSaveable { mutableStateOf("all") }

    Loadable(vm, pollMillis = 30_000, live = setOf("device_usage_logs", "device_commands"), load = {
        coroutineScope {
            val logs = async { vm.repo.usageLogs() }
            val commands = async { vm.repo.commands(200) }
            val devices = async { vm.repo.devices() }
            Triple(logs.await(), commands.await(), devices.await())
        }
    }) { (logs, commands, devices) ->
        val names = remember(devices) { devices.associate { it.id to it.name } }
        val q = query.trim()
        val deviceLogs = logs.filter { device == "all" || it.deviceId == device }
        val deviceCommands = commands.filter { device == "all" || it.deviceId == device }
        val shownLogs = deviceLogs.filter { log ->
            (usageFilter == "all" || log.eventType == usageFilter) && (q.isEmpty() || listOf(t.usageSummary(log), log.summary, names[log.deviceId].orEmpty(), log.eventType).any { it.contains(q, true) })
        }
        val shownCommands = deviceCommands.filter { cmd ->
            (commandFilter == "all" || cmd.status == commandFilter) && (q.isEmpty() || listOf(t.commandLabel(cmd), names[cmd.deviceId].orEmpty(), cmd.note.orEmpty()).any { it.contains(q, true) })
        }
        ScreenList(ListStyle.Wide) {
            if (devices.isNotEmpty()) item {
                ScrollRow {
                    devices.filter { device == "all" || it.id == device }.forEach { d ->
                        val online = isDeviceOnline(d.lastSeenAt)
                        Panel(Modifier.width(260.dp)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text(d.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Pill(t(if (online) "logs.online" else "logs.offline"), if (online) Tone.Ok else Tone.Neutral)
                                }
                                Muted((d.osPlatform ?: t("logs.desktopFallback")) + (d.appVersion?.let { " · v$it" } ?: ""))
                                DetailLine(t("logs.prints"), "${d.printCount}")
                                DetailLine(t("logs.paper"), d.paperRemaining?.let { "~$it" } ?: "-")
                                DetailLine(t("logs.diskLabel"), formatDiskMb(d.diskFreeMb))
                                DetailLine(t("logs.uptimeLabel"), t.logUptime(d.uptimeSeconds))
                            }
                        }
                    }
                }
            }
            item {
                Chips(
                    listOf(
                        "usage" to t("logs.usageTab", "count" to shownLogs.size),
                        "commands" to t("logs.commandsTab", "count" to shownCommands.size),
                    ),
                    tab,
                ) { tab = it }
            }
            item { SearchField(query, { query = it }, t("logs.searchPlaceholder")) }
            item {
                Picker(t("logs.colDevice"), listOf("all" to t("logs.allDevices")) + devices.map { it.id to it.name }, device) { device = it }
            }
            if (tab == "usage") {
                item {
                    val types = listOf("print", "online", "offline", "mode_change", "hardware_alert", "session", "heartbeat")
                    Chips(
                        listOf("all" to "${t("logs.filterAll")} ${deviceLogs.size}") +
                            types.map { type -> type to "${t(eventLabel(type).first)} ${deviceLogs.count { it.eventType == type }}" },
                        usageFilter,
                    ) { usageFilter = it }
                }
                item { Muted(t("logs.entriesShown", "count" to shownLogs.size)) }
                if (shownLogs.isEmpty()) item { EmptyState(t("logs.emptyUsage")) }
                grid(shownLogs, 460.dp, key = { it.id }) { log ->
                    val (label, tone) = eventLabel(log.eventType)
                    val detail = t.usageDetail(log.metadata)
                    val meta = "${t.deviceName(log.deviceId, names)} · ${formatWib(log.createdAt, t.locale)}"
                    Panel {
                        ItemRow(t.usageSummary(log), if (detail.isEmpty()) meta else "$meta\n$detail") {
                            Pill(t(label), tone)
                        }
                    }
                }
            } else {
                item {
                    Chips(
                        listOf("all" to "${t("logs.filterAll")} ${deviceCommands.size}") +
                            listOf("pending", "acknowledged", "expired").map { s ->
                                s to "${t("logs.status" + s.replaceFirstChar(Char::uppercase))} ${deviceCommands.count { it.status == s }}"
                            },
                        commandFilter,
                    ) { commandFilter = it }
                }
                item { Muted(t("logs.entriesShown", "count" to shownCommands.size)) }
                if (shownCommands.isEmpty()) item { EmptyState(t("logs.emptyCommands")) }
                grid(shownCommands, 460.dp, key = { it.id }) { cmd ->
                    Panel { CommandRow(cmd, names) { vm.cancelCommand(cmd) } }
                }
            }
        }
    }
}
