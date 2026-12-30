package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.platform.*
import androidx.compose.ui.input.key.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.arwndoprtma.ibooth.dash.AppConfig
import space.arwndoprtma.ibooth.dash.data.ApiException
import space.arwndoprtma.ibooth.dash.data.Legal

const val WEB_DASH_URL = "https://dash.ibooth.arwndoprtma.space"

@Composable
fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, text: String) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LoginScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf("login") }
    var business by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(vm.storage.rememberedEmail) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf("") }
    var recoveryToken by remember { mutableStateOf<String?>(null) }
    var age by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var legalDoc by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    var rememberEmail by rememberSaveable { mutableStateOf(true) }
    var captcha by remember { mutableStateOf<String?>(null) }
    var captchaError by remember { mutableStateOf<String?>(null) }
    var captchaRound by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val needsCaptcha = AppConfig.TURNSTILE_SITE_KEY.isNotBlank() && mode != "recover"

    fun resetCaptcha() {
        captcha = null
        captchaError = null
        captchaRound++
    }

    fun switch(next: String) {
        mode = next
        error = null
        info = null
        password = ""
        confirm = ""
        visible = false
        recoveryToken = null
        if (next != "recover") resetCaptcha()
    }

    BackHandler(enabled = mode != "login") { switch("login") }

    fun submit() {
        error = null
        info = null
        if (mode == "register" && (!age || !accepted)) { error = t("login.needLegal"); return }
        if ((mode == "register" || mode == "recover") && password.length < 6) { error = t("reset.minLength"); return }
        if (mode == "recover" && password != confirm) { error = t("reset.mismatch"); return }
        if (needsCaptcha && captcha == null) { error = t("login.needCaptcha"); return }
        loading = true
        scope.launch {
            try {
                val mail = email.trim()
                when (mode) {
                    "forgot" -> {
                        vm.client.requestPasswordReset(mail, captcha)
                        switch("recover")
                        info = t("login.resetSent")
                    }
                    "recover" -> {
                        val token = recoveryToken ?: vm.client.verifyRecovery(mail, recovery).also { recoveryToken = it }
                        vm.client.updatePassword(token, password)
                        switch("login")
                        info = t("mobile.passwordUpdated")
                    }
                    "register" -> {
                        vm.storage.rememberedEmail = if (rememberEmail) mail else ""
                        if (!vm.client.signUp(mail, password, business.trim(), captcha)) {
                            switch("login")
                            info = t("login.registerConfirm")
                        }
                    }
                    else -> {
                        vm.storage.rememberedEmail = if (rememberEmail) mail else ""
                        vm.client.signIn(mail, password, captcha)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when {
                    e is ApiException && e.message == "invalid_recovery" -> t("mobile.invalidRecovery")
                    e is ApiException -> e.message
                    else -> vm.describe(e)
                }
                if (needsCaptcha) resetCaptcha()
            } finally {
                loading = false
            }
        }
    }

    val eye: @Composable () -> Unit = {
        IconButton(onClick = { visible = !visible }) {
            Icon(
                if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                t(if (visible) "login.hidePassword" else "login.showPassword"),
            )
        }
    }

    val ready = email.isNotBlank() && when (mode) {
        "forgot" -> true
        "recover" -> recovery.isNotBlank() && password.isNotEmpty() && confirm.isNotEmpty()
        else -> password.isNotEmpty()
    }
    val canSubmit = !loading && vm.client.isConfigured && ready
    AuthFrame(Modifier.onKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) && canSubmit) { submit(); true } else false
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!LocalLayout.current.expanded) Logo()
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.setLanguage(if (t.language == "id") "en" else "id") }) {
                Text(if (t.language == "id") "English" else "Bahasa Indonesia")
            }
        }
        Spacer(Modifier.height(4.dp))
        val (heading, subtitle) = when (mode) {
            "register" -> "login.headingRegister" to "login.subtitleRegister"
            "forgot" -> "login.headingForgot" to "login.subtitleForgot"
            "recover" -> "reset.title" to "reset.subtitle"
            else -> "login.headingLogin" to "login.subtitleLogin"
        }
        Text(t(heading), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Muted(t(subtitle))
        if (!vm.client.isConfigured) {
            Text(t("mobile.missingConfig"), color = MaterialTheme.colorScheme.error)
        }
        if (mode == "login" || mode == "register") {
            Chips(listOf("login" to t("login.tabLogin"), "register" to t("login.tabRegister")), mode) { if (it != mode) switch(it) }
        }
        info?.let { Text(it, color = LocalStatus.current.ok, style = MaterialTheme.typography.bodyMedium) }
        if (mode == "register") Field(business, { business = it.take(80) }, t("login.businessName"), placeholder = t("login.businessNamePlaceholder"))
        Field(email, { email = it }, t("common.email"), keyboard = KeyboardType.Email, placeholder = t("login.emailPlaceholder"))
        if (mode == "recover") {
            Field(recovery, { recovery = it; recoveryToken = null }, t("mobile.recoveryLink"), hint = t("mobile.recoveryHint"))
            Field(password, { password = it }, t("reset.newPassword"), password = !visible, keyboard = KeyboardType.Password, trailing = eye, hint = t("reset.passwordPlaceholder"))
            Field(confirm, { confirm = it }, t("reset.confirmPassword"), password = !visible, keyboard = KeyboardType.Password)
        } else if (mode != "forgot") {
            Field(
                password, { password = it }, t("common.password"),
                password = !visible, keyboard = KeyboardType.Password, trailing = eye,
                hint = if (mode == "register") t("login.passwordHint") else null,
            )
            CheckRow(rememberEmail, { rememberEmail = it }, t("login.rememberEmail"))
        }
        if (mode == "register") {
            Panel {
                Legal.DOCUMENTS.forEachIndexed { i, slug ->
                    if (i > 0) Divider()
                    ItemRow(t("legal.docs.$slug.title"), t("legal.docs.$slug.summary"), onClick = { legalDoc = slug }, chevron = true)
                }
            }
            CheckRow(age, { age = it }, t("login.ageConfirm"))
            CheckRow(accepted, { accepted = it }, t("legal.acceptAll"))
        }
        if (needsCaptcha) {
            key(captchaRound, LocalDark.current) {
                Captcha(
                    onToken = { captcha = it; captchaError = null },
                    onError = { captcha = null; captchaError = it },
                )
            }
            captchaError?.let { code ->
                val message = when (code) {
                    CAPTCHA_MISSING -> t("mobile.captchaUnavailable")
                    CAPTCHA_NO_BROWSER -> t("mobile.noBrowser")
                    else -> t("login.turnstileFailed", "code" to code)
                }
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = ::resetCaptcha) { Text(t("login.reloadCaptcha")) }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Button(
            onClick = ::submit,
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(t(when {
                loading -> "common.processing"
                mode == "register" -> "login.submitRegister"
                mode == "forgot" -> "login.submitForgot"
                mode == "recover" -> "reset.save"
                else -> "login.submitLogin"
            }))
        }
        when (mode) {
            "login" -> {
                TextButton(onClick = { switch("forgot") }, Modifier.fillMaxWidth()) { Text(t("login.forgotPassword")) }
                Muted(t("login.iboothAccountNotice"))
            }
            "forgot" -> {
                TextButton(onClick = { switch("recover") }, Modifier.fillMaxWidth()) { Text(t("mobile.haveRecovery")) }
                TextButton(onClick = { switch("login") }, Modifier.fillMaxWidth()) { Text(t("login.backToLogin")) }
            }
            "recover" -> TextButton(onClick = { switch("login") }, Modifier.fillMaxWidth()) { Text(t("reset.backToLogin")) }
        }
    }
    legalDoc?.let { LegalDialog(it) { legalDoc = null } }
}

@Composable
fun LegalScreen(vm: AppViewModel) {
    val t = LocalStrings.current
    var age by rememberSaveable { mutableStateOf(false) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var legalDoc by remember { mutableStateOf<String?>(null) }
    AuthFrame {
        Logo()
        Text(t("legal.acceptTitle"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Muted(t("legal.acceptIntro"))
        Panel {
            Legal.DOCUMENTS.forEachIndexed { i, slug ->
                if (i > 0) Divider()
                ItemRow(
                    t("legal.docs.$slug.title"),
                    t("legal.docs.$slug.summary"),
                    onClick = { legalDoc = slug },
                    chevron = true,
                )
            }
        }
        CheckRow(age, { age = it }, t("legal.ageConfirm"))
        CheckRow(accepted, { accepted = it }, t("legal.acceptAll"))
        Button(
            onClick = { vm.run(onDone = vm::boot) { vm.client.acceptLegal(); null } },
            enabled = age && accepted && !vm.busy,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text(t("legal.acceptSubmit")) }
        TextButton(onClick = vm::signOut, modifier = Modifier.fillMaxWidth()) { Text(t("common.logout")) }
    }
    legalDoc?.let { LegalDialog(it) { legalDoc = null } }
}
