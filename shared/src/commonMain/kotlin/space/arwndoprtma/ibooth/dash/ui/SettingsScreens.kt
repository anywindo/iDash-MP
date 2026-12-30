package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.platform.LocalPlatform
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.arwndoprtma.ibooth.dash.data.PaymentConfig
import space.arwndoprtma.ibooth.dash.data.TeamMember
import space.arwndoprtma.ibooth.dash.data.jsonOf
import space.arwndoprtma.ibooth.dash.data.string

@Composable
private fun FormPage(subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    CenteredColumn {
        Muted(subtitle)
        content()
    }
}

@Composable
private fun FormPanel(content: @Composable ColumnScope.() -> Unit) {
    Panel { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
}

@Composable
private fun SaveButton(vm: AppViewModel, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val t = LocalStrings.current
    Button(onClick = onClick, enabled = enabled && !vm.busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (vm.busy) t("common.processing") else label)
    }
}

@Composable
fun MerchantScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val tenant = vm.ready.tenant
    var name by rememberSaveable { mutableStateOf(tenant.merchantName) }
    var price by rememberSaveable { mutableStateOf("${tenant.defaultPriceIdr}") }
    var reprint by rememberSaveable { mutableStateOf(tenant.reprintPriceIdr?.toString().orEmpty()) }
    var timeout by rememberSaveable { mutableStateOf("${tenant.qrisExpirySeconds}") }

    FormPage(t("pages.merchantSubtitle")) {
        FormPanel {
            Field(name, { name = it.take(80) }, t("settingsForms.merchantName"))
            NumberField(price, { price = it }, t("settingsForms.sessionPrice"), hint = t("settingsForms.sessionPriceDesc"), prefix = "Rp ")
            NumberField(reprint, { reprint = it }, t("settingsForms.reprintPrice"), hint = t("settingsForms.reprintPriceDesc"), prefix = "Rp ")
            NumberField(
                timeout, { timeout = it }, t("settingsForms.paymentTimeout"),
                hint = t("settingsForms.paymentTimeoutDesc"), suffix = t("settingsForms.secondsUnit"),
            )
        }
        Muted(t("settingsForms.merchantFooter"))
        SaveButton(vm, t("settingsForms.saveMerchant"), name.isNotBlank() && price.isNotEmpty() && timeout.isNotEmpty()) {
            vm.run {
                vm.saveTenant(jsonOf(
                    "merchantName" to name.trim(),
                    "defaultPriceIdr" to price.toLong(),
                    "reprintPriceIdr" to reprint.toLongOrNull(),
                    "qrisExpirySeconds" to timeout.toInt(),
                ))
                t("settingsForms.merchantSaved")
            }
        }
    }
}

@Composable
fun AlertsScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val tenant = vm.ready.tenant
    var enabled by rememberSaveable { mutableStateOf(tenant.alertsEnabled) }
    var webhook by rememberSaveable { mutableStateOf(tenant.alertWebhookUrl.orEmpty()) }
    var chatId by rememberSaveable { mutableStateOf(tenant.alertTelegramChatId.orEmpty()) }
    var threshold by rememberSaveable { mutableStateOf("${tenant.alertLowPaperThreshold}") }

    FormPage(t("pages.alertsSubtitle")) {
        Panel {
            SwitchRow(t("settingsForms.enableAlerts"), enabled, { enabled = it }, t("settingsForms.enableAlertsDesc"))
        }
        FormPanel {
            Field(webhook, { webhook = it }, t("settingsForms.webhookUrl"), hint = t("settingsForms.webhookUrlDesc"), keyboard = KeyboardType.Uri)
            Field(chatId, { chatId = it }, t("settingsForms.telegramChatId"), hint = t("settingsForms.telegramChatIdDesc"))
            NumberField(threshold, { threshold = it }, t("settingsForms.lowPaper"), hint = t("settingsForms.lowPaperDesc"))
        }
        Muted(t("settingsForms.alertsFooter"))
        OutlinedButton(enabled = !vm.busy && webhook.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
            vm.run {
                vm.api("POST", "/api/tenant/alerts/test", jsonOf("alertWebhookUrl" to webhook.trim(), "alertTelegramChatId" to chatId.trim()))
                t("settingsForms.alertTestSent")
            }
        }) { Text(t("settingsForms.testAlert")) }
        SaveButton(vm, t("settingsForms.saveAlerts"), threshold.isNotEmpty()) {
            vm.run {
                vm.saveTenant(jsonOf(
                    "merchantName" to tenant.merchantName,
                    "defaultPriceIdr" to tenant.defaultPriceIdr,
                    "qrisExpirySeconds" to tenant.qrisExpirySeconds,
                    "alertsEnabled" to enabled,
                    "alertWebhookUrl" to webhook.trim().ifEmpty { null },
                    "alertTelegramChatId" to chatId.trim().ifEmpty { null },
                    "alertLowPaperThreshold" to threshold.toInt(),
                ))
                t("settingsForms.alertsSaved")
            }
        }
    }
}

@Composable
fun PaymentScreen(vm: AppViewModel) {
    Loadable(vm, load = vm.repo::paymentConfig) { config -> PaymentForm(vm, config) }
}

@Composable
private fun PaymentForm(vm: AppViewModel, config: PaymentConfig) {
    val t = LocalStrings.current
    val platform = LocalPlatform.current
    val owner = vm.ready.isOwner
    var environment by rememberSaveable(config) { mutableStateOf(config.environment) }
    var merchantId by rememberSaveable(config) { mutableStateOf(config.merchantId.orEmpty()) }
    var enabled by rememberSaveable(config) { mutableStateOf(config.isEnabled) }
    var serverKey by remember(config) { mutableStateOf("") }
    var password by remember(config) { mutableStateOf("") }
    val webhook = "$WEB_DASH_URL/api/webhooks/midtrans"

    FormPage(t("pages.paymentSubtitle")) {
        if (!owner) Text(t("settingsForms.ownerOnly"), color = MaterialTheme.colorScheme.error)
        FormPanel {
            Muted(t("settingsForms.midtransEnv"))
            Chips(listOf("sandbox" to t("settingsForms.sandbox"), "production" to t("settingsForms.production")), environment) {
                if (owner) environment = it
            }
            Field(merchantId, { merchantId = it }, t("settingsForms.merchantId"), hint = t("settingsForms.optional"), enabled = owner)
            Field(
                serverKey, { serverKey = it }, t("settingsForms.serverKey"),
                hint = config.serverKeyHint?.let { t("settingsForms.serverKeySaved", "hint" to it) } ?: t("settingsForms.serverKeyHint"),
                password = true, enabled = owner,
            )
        }
        Panel { SwitchRow(t("settingsForms.enablePayment"), enabled, { enabled = it }, t("settingsForms.enablePaymentDesc"), owner) }
        Muted(t("settingsForms.midtransFooter"))
        if (owner) {
            OutlinedButton(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                vm.run {
                    val res = vm.api("POST", "/api/tenant/payment-config/test", jsonOf("environment" to environment, "serverKey" to serverKey.trim()))
                    res.string("message") ?: t("settingsForms.midtransValid")
                }
            }) { Text(t("settingsForms.testConnection")) }
            Field(password, { password = it }, t("settingsForms.confirmPassword"), hint = t("settingsForms.confirmPasswordDesc"), password = true)
            SaveButton(vm, t("settingsForms.saveMidtrans"), password.isNotEmpty()) {
                vm.run(onDone = { password = ""; serverKey = "" }) {
                    vm.api("POST", "/api/tenant/payment-config", jsonOf(
                        "environment" to environment,
                        "merchantId" to merchantId.trim(),
                        "serverKey" to serverKey.trim(),
                        "isEnabled" to enabled,
                        "password" to password,
                    ))
                    t("settingsForms.midtransSaved")
                }
            }
        }
        Section(t("settingsForms.webhookTitle"), footer = t("settingsForms.webhookFooter")) {
            ItemRow(t("settingsForms.paymentNotificationUrl"), webhook) {
                IconButton(onClick = { platform.copyText(webhook); vm.toast(t("settingsForms.webhookCopied")) }) {
                    Icon(Icons.Outlined.ContentCopy, t("settingsForms.copyUrl"))
                }
            }
        }
    }
}

@Composable
fun TeamScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val owner = vm.ready.isOwner
    val me = vm.client.session.value?.userId
    var email by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("admin") }
    var removing by remember { mutableStateOf<TeamMember?>(null) }

    Loadable(vm, load = vm.repo::team) { members ->
        ScreenList {
            item { Muted(t("pages.teamSubtitle")) }
            item {
                Section(t("team.title"), footer = t(if (owner) "team.ownerFooter" else "team.adminFooter")) {
                    members.forEachIndexed { i, m ->
                        if (i > 0) Divider()
                        ItemRow(if (m.userId == me) "${m.email} ${t("team.you")}" else m.email, t("team.role", "role" to m.role)) {
                            if (owner && m.userId != me) TextButton(onClick = { removing = m }) {
                                Text(t("team.remove"), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            if (owner) item {
                FormPanel {
                    Field(email, { email = it }, t("common.email"), keyboard = KeyboardType.Email)
                    Chips(listOf("admin" to t("team.admin"), "owner" to t("team.owner")), role) { role = it }
                    SaveButton(vm, t("team.addMember"), email.contains("@")) {
                        vm.run(onDone = { email = "" }) {
                            vm.api("POST", "/api/tenant/members", jsonOf("email" to email.trim(), "role" to role))
                            t("team.addSuccess", "email" to email.trim(), "role" to role)
                        }
                    }
                }
            }
        }
        removing?.let { m ->
            FormDialog(
                title = "${t("team.remove")} ${m.email}?",
                confirm = t("team.remove"),
                busy = vm.busy,
                destructive = true,
                onDismiss = { removing = null },
                onConfirm = {
                    vm.run(onDone = { removing = null }) {
                        vm.api("DELETE", "/api/tenant/members/${m.userId}")
                        t("team.removeSuccess", "email" to m.email)
                    }
                },
            ) { Text(t("mobile.removeMember")) }
        }
    }
}
