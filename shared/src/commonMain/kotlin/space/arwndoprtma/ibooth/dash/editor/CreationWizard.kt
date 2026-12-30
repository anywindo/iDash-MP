package space.arwndoprtma.ibooth.dash.editor

import space.arwndoprtma.ibooth.dash.platform.rememberImagePicker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.arwndoprtma.ibooth.dash.ui.*

@Composable
fun CreationWizard(s: EditorSession) {
    val t = LocalStrings.current
    val scope = rememberCoroutineScope()
    var quick by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var theme by remember { mutableStateOf("General") }
    var style by remember { mutableStateOf("Light") }
    var frame by remember { mutableStateOf("") }
    var size by remember { mutableStateOf(0 to 0) }
    var slots by remember { mutableStateOf<List<Layer>>(emptyList()) }
    var analyzing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val close = { s.wizard = false }

    fun build() = wizardTemplate(name.trim().ifEmpty { t("editor.untitled") }, description, tags, theme, style, frame, size, slots)

    fun openFull() {
        val touched = name.isNotEmpty() || description.isNotEmpty() || frame.isNotEmpty() || tags.isNotEmpty() || theme != "General" || style != "Light"
        s.reset(if (touched) build() else EditorTemplate.blank(t("editor.untitled")))
        close()
    }

    val pick = rememberImagePicker { uri ->
        analyzing = true
        status = null
        scope.launch {
            try {
                val (src, bitmap) = s.importImage(uri)
                val (w, h) = wizardCanvasSize(bitmap.width, bitmap.height)
            val (found, key) = s.analyze(src, w, h)
                frame = src; size = w to h; slots = found
                status = if (key == "editor.ai.detected") t("editor.toast.wizardDetected", "count" to found.size) else t(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = t("editor.toast.wizardAnalyzeFailed")
            } finally {
                analyzing = false
            }
        }
    }

    PageDialog(close) {
        Column(Modifier.imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t(if (quick) "editor.wizard.titleQuick" else "editor.wizard.titleNew"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(close) { Icon(Icons.Outlined.Close, t("editor.wizard.close")) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!quick) {
                    Panel { ItemRow(t("editor.wizard.quickMode"), t("editor.wizard.quickModeDesc"), Icons.Outlined.AutoAwesome, Tone.Accent, onClick = { quick = true }, chevron = true) }
                    Panel { ItemRow(t("editor.wizard.fullEditor"), t("editor.wizard.fullEditorDesc"), Icons.Outlined.Edit, onClick = ::openFull, chevron = true) }
                } else {
                    Field(name, { name = it.take(120) }, t("editor.wizard.name"), placeholder = t("editor.wizard.namePlaceholder"))
                    Field(description, { description = it.take(1000) }, t("editor.wizard.description"), lines = 2, placeholder = t("editor.wizard.descriptionPlaceholder"))
                    ThemePickers(theme, { theme = it }, style, { style = it })
                    Field(tags, { tags = it }, t("editor.wizard.tags"), placeholder = t("editor.wizard.tagsPlaceholder"))
                    Text(t("editor.wizard.frameImage"), fontWeight = FontWeight.Bold)
                    if (analyzing) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Muted(t("editor.wizard.analyzing"))
                    } else if (frame.isEmpty()) {
                        Panel { ItemRow(t("mobile.pickFrame"), t("editor.wizard.dropHint"), Icons.Outlined.Upload, onClick = pick) }
                    } else {
                        TemplatePreview(size.first, size.second, "#ffffff", frame, slotsFromLayers(slots), 280.dp)
                        TextButton({ frame = ""; size = 0 to 0; slots = emptyList(); status = null }) { Text(t("editor.wizard.removeFrame")) }
                    }
                    status?.let { Muted(it) }
                }
            }
            if (quick) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        when {
                            name.isBlank() -> status = t("editor.toast.wizardNeedName")
                            frame.isEmpty() -> status = t("editor.toast.wizardNeedFrame")
                            slots.isEmpty() -> status = t("editor.toast.wizardNeedAdvanced")
                            else -> {
                                val next = build()
                                s.reset(next)
                                close()
                                s.save(next)
                            }
                        }
                    },
                    Modifier.fillMaxWidth(), enabled = !analyzing,
                ) { Text(t("editor.wizard.save")) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ quick = false }) { Text(t("editor.wizard.back")) }
                    OutlinedButton(::openFull, Modifier.weight(1f), enabled = !analyzing) { Text(t("editor.wizard.openFull")) }
                }
            }
        }
    }
}
