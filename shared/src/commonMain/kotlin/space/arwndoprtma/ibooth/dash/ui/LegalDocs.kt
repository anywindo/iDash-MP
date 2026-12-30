package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.platform.readAssetText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.serialization.Serializable
import space.arwndoprtma.ibooth.dash.data.AppJson
import space.arwndoprtma.ibooth.dash.data.Legal

@Serializable
private data class LegalSection(val heading: String, val paragraphs: List<String> = emptyList(), val bullets: List<String> = emptyList())

@Serializable
private data class LegalDoc(val slug: String, val title: String, val description: String, val sections: List<LegalSection>)

@Composable
fun LegalDialog(initial: String, onDismiss: () -> Unit) {
    val t = LocalStrings.current
    var slug by remember { mutableStateOf(initial) }
    val docs = remember(t.language) {
        AppJson.decodeFromString<Map<String, LegalDoc>>(readAssetText("legal/${t.language}.json"))
    }
    val doc = docs.getValue(slug)
    PageDialog(onDismiss) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("legal.header"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, t("common.close")) }
            }
            key(slug) {
                LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill(t("legal.version", "version" to Legal.VERSION), Tone.Accent)
                            Text(doc.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                            Muted(doc.description)
                        }
                    }
                    items(doc.sections) { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(section.heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            section.paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            section.bullets.forEach { bullet ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("•")
                                    Text(bullet, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    item {
                        Section(t("legal.otherDocs")) {
                            Legal.DOCUMENTS.filter { it != slug }.forEachIndexed { i, other ->
                                if (i > 0) Divider()
                                ItemRow(t("legal.docs.$other.title"), onClick = { slug = other }, chevron = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LegalIndexScreen() {
    val t = LocalStrings.current
    var open by remember { mutableStateOf<String?>(null) }
    ScreenList {
        item { Muted(t("legal.indexIntro", "date" to t("legal.effectiveDate"))) }
        item {
            Section(t("legal.indexTitle")) {
                Legal.DOCUMENTS.forEachIndexed { i, slug ->
                    if (i > 0) Divider()
                    ItemRow(t("legal.docs.$slug.title"), t("legal.docs.$slug.summary"), onClick = { open = slug }, chevron = true)
                }
            }
        }
    }
    open?.let { LegalDialog(it) { open = null } }
}
