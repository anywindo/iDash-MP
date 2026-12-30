package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.platform.rememberFileSaver
import space.arwndoprtma.ibooth.dash.platform.LocalPlatform
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import space.arwndoprtma.ibooth.dash.data.*

@Composable
fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Muted(label, Modifier.weight(0.4f))
        Text(value, Modifier.weight(0.6f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private val PrettyJson = Json { prettyPrint = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    val t = LocalStrings.current
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier, shape = MaterialTheme.shapes.small) {
        Column {
            Muted(label, maxLines = 1)
            Text(value.ifEmpty { "-" }, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (open) {
        val initial = value.takeIf { it.isNotEmpty() }?.let(LocalDate::parse) ?: wibDate(Instant.now())
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.epochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(LocalDate.ofEpochDay(it.floorDiv(86_400_000L)).toString()) }
                    open = false
                }) { Text(t("common.save")) }
            },
            dismissButton = { TextButton(onClick = { onChange(""); open = false }) { Text(t("devices.reset")) } },
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val platform = LocalPlatform.current
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("all") }
    var range by rememberSaveable { mutableStateOf("all") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("all") }
    var device by rememberSaveable { mutableStateOf("all") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val exporter = rememberFileSaver("text/csv") { result ->
        result.onSuccess { vm.toast(t("mobile.csvSaved")) }.onFailure { vm.toast(vm.describe(it)) }
    }

    Loadable(vm, pollMillis = 30_000, live = setOf("transactions"), load = {
        coroutineScope {
            val txs = async { vm.repo.transactions() }
            val devices = async { vm.repo.devices() }
            txs.await() to devices.await()
        }
    }) { (txs, devices) ->
        val names = remember(devices) { devices.associate { it.id to it.name } }
        val counts = remember(txs) { txs.groupingBy { it.effectiveStatus() }.eachCount() }
        val shown = remember(txs, query, status, range, from, to, type, device) {
            filterTransactions(txs, query, status, range, from, to, type, device)
        }
        val paid = shown.filter { it.status == "paid" }

        ScreenList {
            item { SearchField(query, { query = it }, t("transactions.searchPlaceholder")) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Chips(
                        listOf("all" to "${t("transactions.statusAll")} ${txs.size}") +
                            listOf("paid", "pending", "expired", "failed", "cancelled").map { it to "${t.txStatus(it)} ${counts[it] ?: 0}" },
                        status,
                    ) { status = it }
                    Chips(
                        listOf(
                            "all" to t("transactions.dateAll"),
                            "today" to t("transactions.dateToday"),
                            "7d" to t("transactions.date7d"),
                            "30d" to t("transactions.date30d"),
                            "custom" to t("transactions.dateCustom"),
                        ),
                        range,
                    ) { range = it }
                    if (range == "custom") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateButton(t("transactions.fromDateAria"), from, Modifier.weight(1f)) { from = it }
                        Muted(t("transactions.dateTo"))
                        DateButton(t("transactions.toDateAria"), to, Modifier.weight(1f)) { to = it }
                    }
                    Chips(
                        listOf("all" to t("transactions.allTypes"), "session" to t("transactions.sessionPhoto"), "reprint" to t("transactions.reprint")),
                        type,
                    ) { type = it }
                    Picker(
                        t("transactions.colDevice"),
                        listOf("all" to t("transactions.allDevices"), "unbound" to t("transactions.unboundDevice")) + devices.map { it.id to it.name },
                        device,
                    ) { device = it }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muted(
                        t(
                            "transactions.summary",
                            "count" to shown.size,
                            "paidCount" to paid.size,
                            "amount" to formatIdr(paid.sumOf { it.amountIdr }),
                        ),
                        Modifier.weight(1f),
                    )
                    OutlinedButton(enabled = shown.isNotEmpty(), onClick = {
                        exporter("ibooth-transactions-${wibDate(Instant.now())}.csv", t.transactionsCsv(shown, names).encodeToByteArray())
                    }) {
                        Icon(Icons.Outlined.Download, null)
                        Text(t("transactions.exportCsv"))
                    }
                }
            }
            if (shown.isEmpty()) item { EmptyState(t("transactions.empty")) }
            items(shown, key = { it.id }) { tx ->
                Panel { TransactionRow(tx, names) { selectedId = tx.id } }
            }
        }

        txs.firstOrNull { it.id == selectedId }?.let { tx ->
            var webhook by remember(tx.id) { mutableStateOf<JsonObject?>(null) }
            LaunchedEffect(tx.id, tx.status) { webhook = runCatching { vm.repo.transactionWebhook(tx.id) }.getOrNull() }
            DetailSheet(t("transactions.detailTitle"), onDismiss = { selectedId = null }) {
                if (!LocalSheetHasTitle.current) Text(t("transactions.detailTitle"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(formatIdr(tx.amountIdr), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                val s = tx.effectiveStatus()
                Pill(t.txStatus(s), txTone(s))
                DetailLine(t("transactions.colOrderId"), tx.orderId)
                DetailLine(t("transactions.colType"), t(if (tx.isReprint) "transactions.reprint" else "transactions.sessionBooth"))
                DetailLine(t("transactions.colDevice"), t.deviceName(tx.deviceId, names))
                DetailLine(t("transactions.providerTxId"), tx.providerTxId ?: "-")
                DetailLine(t("transactions.colCreated"), formatWibFull(tx.createdAt, t.locale))
                DetailLine(t("transactions.colPaid"), formatWibFull(tx.paidAt, t.locale))
                DetailLine(t("transactions.colExpires"), formatWibFull(tx.expiresAt, t.locale))
                webhook?.let { payload ->
                    Muted(t("transactions.webhookPayload"))
                    Text(
                        PrettyJson.encodeToString(JsonObject.serializer(), payload),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                            .horizontalScroll(rememberScrollState()).padding(10.dp),
                    )
                }
                if (tx.status == "pending") Button(
                    enabled = !vm.busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        vm.run {
                            val updated = vm.api("POST", "/api/transactions/${tx.id}/sync").field<Transaction>("transaction")
                            val key = if (updated.status != tx.status) "transactions.statusUpdated" else "transactions.statusUnchanged"
                            t(key, "orderId" to tx.orderId, "status" to t.txStatus(updated.status))
                        }
                    },
                ) { Text(t("transactions.checkStatusMidtrans")) }
            }
        }
    }
}
