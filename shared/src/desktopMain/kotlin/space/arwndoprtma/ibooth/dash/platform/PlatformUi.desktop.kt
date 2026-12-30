package space.arwndoprtma.ibooth.dash.platform

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import space.arwndoprtma.ibooth.dash.AppConfig
import space.arwndoprtma.ibooth.dash.graphics.Gfx
import space.arwndoprtma.ibooth.dash.ui.LocalDark
import space.arwndoprtma.ibooth.dash.ui.LocalStatus
import space.arwndoprtma.ibooth.dash.ui.LocalStrings
import space.arwndoprtma.ibooth.dash.ui.Muted
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

private var lastDir: String? = null

private fun fileDialog(mode: Int, name: String): File? {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    val dialog = FileDialog(owner, "iBooth Dash", mode)
    lastDir?.let { dialog.directory = it }
    dialog.file = name
    if (mode == FileDialog.LOAD) dialog.setFilenameFilter { _, n -> n.substringAfterLast('.').lowercase() in setOf("png", "webp", "jpg", "jpeg") }
    dialog.isVisible = true
    val chosen = dialog.file ?: return null
    lastDir = dialog.directory
    return File(dialog.directory, chosen)
}

@Composable
actual fun rememberImagePicker(onPicked: (PickedImage) -> Unit): () -> Unit {
    val callback by rememberUpdatedState(onPicked)
    return {
        fileDialog(FileDialog.LOAD, if (isWindows) "*.png;*.webp;*.jpg;*.jpeg" else "")?.let { file ->
            callback(PickedImage { maxDim -> withContext(ioDispatcher) { Gfx.decode(file.readBytes(), maxDim) } })
        }
    }
}

@Composable
actual fun rememberFileSaver(mime: String, onResult: (Result<Unit>) -> Unit): (String, ByteArray) -> Unit {
    val callback by rememberUpdatedState(onResult)
    return { name, bytes ->
        fileDialog(FileDialog.SAVE, name)?.let { chosen ->
            val ext = name.substringAfterLast('.', "")
            val file = if (ext.isNotEmpty() && chosen.extension.isEmpty()) File(chosen.parentFile, "${chosen.name}.$ext") else chosen
            callback(runCatching { file.writeBytes(bytes) })
        }
    }
}

internal class BackEntry(val priority: Int, var enabled: Boolean, var action: () -> Unit)

internal val backEntries = mutableListOf<BackEntry>()

@Composable
actual fun BackHandler(enabled: Boolean, priority: Int, onBack: () -> Unit) {
    val entry = remember(priority) { BackEntry(priority, enabled, onBack) }
    entry.enabled = enabled
    entry.action = onBack
    DisposableEffect(entry) {
        backEntries += entry
        onDispose { backEntries -= entry }
    }
}

@Composable
actual fun WithScrollbar(state: LazyListState, content: @Composable () -> Unit) {
    val fg = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxSize()) {
        content()
        VerticalScrollbar(
            rememberScrollbarAdapter(state),
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp),
            style = defaultScrollbarStyle().copy(unhoverColor = fg.copy(alpha = 0.25f), hoverColor = fg.copy(alpha = 0.55f)),
        )
    }
}

@Composable
actual fun Captcha(onToken: (String?) -> Unit, onError: (String) -> Unit) {
    val t = LocalStrings.current
    val token by rememberUpdatedState(onToken)
    val failure by rememberUpdatedState(onError)
    val theme = if (LocalDark.current) "dark" else "light"
    val platform = DesktopPlatform.instance
    var listener by remember { mutableStateOf<CaptchaListener?>(null) }
    var verified by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(listener)
    DisposableEffect(Unit) { onDispose { current?.close() } }

    listener?.let { l ->
        LaunchedEffect(l) {
            val url = l.pageUrl(t.language, theme)
            try {
                val status = withContext(ioDispatcher) {
                    try {
                        val c = URI(url).toURL().openConnection() as HttpURLConnection
                        c.connectTimeout = 10_000; c.readTimeout = 15_000
                        c.responseCode.also { c.disconnect() }
                    } catch (_: Exception) { 0 }
                }
                when {
                    status == 404 -> failure(CAPTCHA_MISSING)
                    status == 0 || status >= 500 -> failure("network")
                    !platform.browse(url) -> failure(CAPTCHA_NO_BROWSER)
                    else -> {
                        val result = l.await()
                        verified = true
                        token(result)
                        platform.onFocusRequest()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure("network")
            } finally {
                l.close()
                if (listener === l) listener = null
            }
        }
    }
    if (verified) LaunchedEffect(Unit) {
        // Turnstile tokens expire after five minutes.
        delay(280_000)
        verified = false
        token(null)
    }

    when {
        verified -> Text("✓ ${t("mobile.captchaDone")}", color = LocalStatus.current.ok, style = MaterialTheme.typography.bodyMedium)
        listener != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Muted(t("mobile.captchaWaiting"), Modifier.weight(1f))
            TextButton(onClick = { listener?.let { platform.browse(it.pageUrl(t.language, theme)) } }) { Text(t("mobile.captchaReopen")) }
        }
        else -> OutlinedButton(
            onClick = {
                token(null) // Clears an error from an earlier attempt.
                try {
                    listener = CaptchaListener(AppConfig.DASH_API_URL.trimEnd('/'), t("mobile.captchaReturned"))
                } catch (_: Exception) {
                    failure("network")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(t("mobile.captchaStart")) }
    }
}
