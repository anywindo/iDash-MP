package space.arwndoprtma.ibooth.dash

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.jetbrains.skia.Image
import space.arwndoprtma.ibooth.dash.platform.DesktopPlatform
import space.arwndoprtma.ibooth.dash.ui.App
import space.arwndoprtma.ibooth.dash.ui.AppViewModel
import space.arwndoprtma.ibooth.dash.ui.IDashTheme
import java.awt.Dimension
import java.awt.Frame
import java.awt.Toolkit
import javax.swing.SwingUtilities

fun main() {
    val platform = DesktopPlatform.install()
    val store = platform.store
    val screen = Toolkit.getDefaultToolkit().screenSize
    val width = (store.getString("window.w")?.toIntOrNull() ?: 1360).coerceIn(480, maxOf(480, screen.width))
    val height = (store.getString("window.h")?.toIntOrNull() ?: 860).coerceIn(560, maxOf(560, screen.height - 60))
    val icon = BitmapPainter(Image.makeFromEncoded(platform.readAsset("brand/app_mark.png")).toComposeImageBitmap())

    application {
        val vm = remember { AppViewModel(platform) }
        val state = rememberWindowState(
            placement = if (store.getBoolean("window.max", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = WindowPosition(Alignment.Center),
            size = DpSize(width.dp, height.dp),
        )
        var confirmQuit by remember { mutableStateOf(false) }
        val quit = {
            val max = state.placement == WindowPlacement.Maximized
            store.putBoolean("window.max", max)
            if (state.placement == WindowPlacement.Floating) {
                store.putString("window.w", state.size.width.value.toInt().toString())
                store.putString("window.h", state.size.height.value.toInt().toString())
            }
            platform.releaseSound()
            exitApplication()
        }
        Window(
            onCloseRequest = {
                val editor = vm.editor
                if (editor != null && editor.loaded && editor.dirty && editor.past.isNotEmpty()) confirmQuit = true else quit()
            },
            state = state,
            title = "iBooth Dash",
            icon = icon,
            onKeyEvent = { e ->
                when {
                    e.type != KeyEventType.KeyDown -> false
                    e.key == Key.Escape || (e.isAltPressed && e.key == Key.DirectionLeft) -> platform.back()
                    e.key == Key.F5 || (e.isCtrlPressed && e.key == Key.R) -> { vm.refresh(); true }
                    else -> false
                }
            },
        ) {
            window.minimumSize = Dimension(480, 560)
            platform.onFocusRequest = {
                SwingUtilities.invokeLater {
                    if (window.extendedState and Frame.ICONIFIED != 0) window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
                    window.toFront()
                    window.requestFocus()
                }
            }
            App(vm)
            if (confirmQuit) {
                val t = vm.strings
                val dark = vm.theme == "dark" || (vm.theme == "system" && isSystemInDarkTheme())
                IDashTheme(dark) {
                    AlertDialog(
                        onDismissRequest = { confirmQuit = false },
                        title = { Text(t("mobile.quitTitle")) },
                        text = { Text(t("mobile.discardBody")) },
                        confirmButton = { TextButton(onClick = quit) { Text(t("mobile.discard"), color = MaterialTheme.colorScheme.error) } },
                        dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text(t("common.cancel")) } },
                    )
                }
            }
        }
    }
}
