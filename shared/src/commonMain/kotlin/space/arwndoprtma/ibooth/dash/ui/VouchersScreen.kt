package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.data.LocalDate
import kotlin.uuid.Uuid
import kotlin.uuid.ExperimentalUuidApi
import space.arwndoprtma.ibooth.dash.platform.LocalPlatform
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import space.arwndoprtma.ibooth.dash.data.KioskDevice
import space.arwndoprtma.ibooth.dash.data.Voucher
import space.arwndoprtma.ibooth.dash.data.formatWib
import space.arwndoprtma.ibooth.dash.data.jsonOf

@Composable
fun VouchersScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val platform = LocalPlatform.current
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Voucher?>(null) }

    Loadable(vm, load = {
        coroutineScope {
            val vouchers = async { vm.repo.vouchers() }
            val devices = async { vm.repo.devices() }
            vouchers.await() to devices.await()
        }
    }) { (vouchers, devices) ->
        val names = devices.associate { it.id to it.name }
        ScreenList(ListStyle.Wide) {
            item {
                Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) { Text(t("vouchers.createTitle")) }
            }
            item { Muted(t("vouchers.listFooter")) }
            if (vouchers.isEmpty()) item { EmptyState(t("vouchers.emptyTitle")) }
            grid(vouchers, 340.dp, key = { it.id }) { v ->
                Panel {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(v.code, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Switch(checked = v.isActive, enabled = !vm.busy, onCheckedChange = { on ->
                                vm.run {
                                    vm.api("PATCH", "/api/tenant/vouchers/${v.id}", jsonOf("isActive" to on))
                                    t(if (on) "vouchers.activated" else "vouchers.deactivated", "code" to v.code)
                                }
                            })
                        }
                        Text(t.discount(v), style = MaterialTheme.typography.bodyMedium)
                        Muted(listOfNotNull(
                            t("vouchers.used", "used" to v.usedCount, "max" to v.maxUses),
                            v.deviceId?.let { names[it] ?: t("vouchers.specificMachine") } ?: t("vouchers.allMachinesLower"),
                            v.expiresAt?.let { t("vouchers.exp", "date" to formatWib(it, t.locale)) },
                        ).joinToString(" · "))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { platform.copyText(v.code); vm.toast(t("vouchers.copySuccess", "code" to v.code)) }) {
                                Icon(Icons.Outlined.ContentCopy, t("vouchers.copyAria", "code" to v.code))
                            }
                            IconButton(onClick = { deleting = v }) {
                                Icon(Icons.Outlined.Delete, t("vouchers.delete"), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        if (creating) CreateVoucherDialog(vm, devices) { creating = false }
        deleting?.let { v ->
            FormDialog(
                title = "${t("vouchers.delete")} ${v.code}?",
                confirm = t("vouchers.delete"),
                busy = vm.busy,
                destructive = true,
                onDismiss = { deleting = null },
                onConfirm = {
                    vm.run(onDone = { deleting = null }) {
                        vm.api("DELETE", "/api/tenant/vouchers/${v.id}")
                        t("vouchers.deleteSuccess", "code" to v.code)
                    }
                },
            ) { Text(t("mobile.deleteVoucher")) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateVoucherDialog(vm: AppViewModel, devices: List<KioskDevice>, onDismiss: () -> Unit) {
    val t = LocalStrings.current
    var code by remember { mutableStateOf(randomVoucherCode()) }
    var type by remember { mutableStateOf("free") }
    var value by remember { mutableStateOf("") }
    var quota by remember { mutableStateOf("1") }
    var device by remember { mutableStateOf<String?>(null) }
    var expiry by remember { mutableStateOf<LocalDate?>(null) }
    var picking by remember { mutableStateOf(false) }
    val valid = Regex("^[A-Z0-9_-]{6,32}$").matches(code) && (quota.toIntOrNull() ?: 0) > 0 && (type == "free" || value.isNotEmpty())

    FormDialog(
        title = t("vouchers.createTitle"),
        confirm = t("vouchers.create"),
        busy = vm.busy,
        enabled = valid,
        onDismiss = onDismiss,
        onConfirm = {
            vm.run(onDone = onDismiss) {
                vm.api("POST", "/api/tenant/vouchers", jsonOf(
                    "code" to code,
                    "discountType" to type,
                    "discountValue" to if (type == "free") 0L else value.toLong(),
                    "maxUses" to quota.toInt(),
                    "deviceId" to device,
                    "expiresAt" to expiry?.let { "${it}T23:59:59+07:00" },
                ))
                t("vouchers.createSuccess", "code" to code)
            }
        },
    ) {
        Field(
            code,
            { code = it.uppercase().filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.take(32) },
            t("vouchers.codeLabel"),
            hint = t("vouchers.codeDesc"),
            trailing = { TextButton(onClick = { code = randomVoucherCode() }) { Text(t("vouchers.random")) } },
        )
        Chips(listOf("free", "fixed", "percent").map { it to t("vouchers.$it") }, type) { type = it; value = "" }
        when (type) {
            "fixed" -> NumberField(value, { value = it }, t("vouchers.fixedLabel"), hint = t("vouchers.fixedDesc"), prefix = "Rp ")
            "percent" -> NumberField(value, { value = it }, t("vouchers.percentLabel"), hint = t("vouchers.percentDesc"), suffix = "%")
        }
        NumberField(quota, { quota = it }, t("vouchers.quota"), hint = t("vouchers.quotaDesc"))
        Picker(t("vouchers.targetDevice"), listOf<Pair<String?, String>>(null to t("vouchers.allMachines")) + devices.map { it.id to it.name }, device) {
            device = it
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                Text(expiry?.toString() ?: t("vouchers.expires"))
            }
            if (expiry != null) TextButton(onClick = { expiry = null }) { Text(t("devices.reset")) }
        }
        Muted(t("vouchers.expiresDesc"))
    }

    if (picking) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = expiry?.let { it.epochDay * 86_400_000L })
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    expiry = picker.selectedDateMillis?.let { LocalDate.ofEpochDay(it.floorDiv(86_400_000L)) }
                    picking = false
                }) { Text(t("common.save")) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(t("common.cancel")) } },
        ) { DatePicker(picker) }
    }
}
