package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.arwndoprtma.ibooth.dash.platform.Host
import space.arwndoprtma.ibooth.dash.platform.WithScrollbar

@Immutable
data class WindowLayout(val width: Dp = 400.dp, val height: Dp = 800.dp) {
    /** Tablet or larger: side navigation replaces the bottom bar. */
    val medium get() = width >= 640.dp
    /** Tablet in landscape or desktop: full sidebar with every destination. */
    val expanded get() = width >= 1000.dp
}

val LocalLayout = staticCompositionLocalOf { WindowLayout() }

enum class ListStyle { Single, Wide, Columns }

internal sealed interface ScreenEntry {
    class Block(val key: Any?, val full: Boolean, val content: @Composable () -> Unit) : ScreenEntry
    class Cells(val key: Any?, val minWidth: Dp, val cells: List<@Composable () -> Unit>) : ScreenEntry
}

class ScreenScope {
    internal val entries = mutableListOf<ScreenEntry>()

    fun item(key: Any? = null, full: Boolean = false, content: @Composable () -> Unit) { entries += ScreenEntry.Block(key, full, content) }

    fun <T> items(list: List<T>, key: ((T) -> Any)? = null, content: @Composable (T) -> Unit) {
        list.forEach { v -> entries += ScreenEntry.Cells(key?.invoke(v), Dp.Unspecified, listOf { content(v) }) }
    }

    /** Cards laid out in as many columns of at least [minWidth] as fit. */
    fun <T> grid(list: List<T>, minWidth: Dp = 340.dp, key: ((T) -> Any)? = null, content: @Composable (T) -> Unit) {
        entries += ScreenEntry.Cells(list.firstOrNull()?.let { key?.invoke(it) }, minWidth, list.map { v -> @Composable { content(v) } })
    }
}

private class RowEntry(val key: Any?, val content: @Composable () -> Unit)

/**
 * Scrollable screen body. On wide windows [ListStyle.Single] keeps a readable centered column,
 * [ListStyle.Wide] uses the width for grids, and [ListStyle.Columns] splits blocks into two columns.
 */
@Composable
fun ScreenList(style: ListStyle = ListStyle.Single, content: ScreenScope.() -> Unit) {
    val entries = ScreenScope().apply(content).entries
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = if (maxWidth >= 700.dp) 24.dp else 16.dp
        val gap = if (maxWidth >= 700.dp) 16.dp else 12.dp
        val limit = if (style == ListStyle.Single) 920.dp else 1600.dp
        val inner = minOf(maxWidth, limit) - pad * 2
        val split = style == ListStyle.Columns && inner >= 760.dp
        val rows = mutableListOf<RowEntry>()
        val pending = mutableListOf<ScreenEntry.Block>()

        fun flush() {
            if (pending.isEmpty()) return
            val blocks = pending.toList()
            pending.clear()
            rows += RowEntry(null) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (side in 0..1) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                        blocks.forEachIndexed { i, b -> if (i % 2 == side) key(b.key ?: i) { b.content() } }
                    }
                }
            }
        }

        for (e in entries) when (e) {
            is ScreenEntry.Block -> if (split && !e.full) pending += e else { flush(); rows += RowEntry(e.key, e.content) }
            is ScreenEntry.Cells -> {
                flush()
                val cols = if (e.minWidth == Dp.Unspecified) 1 else ((inner + gap) / (e.minWidth + gap)).toInt().coerceAtLeast(1)
                if (cols == 1 && e.minWidth == Dp.Unspecified) e.cells.forEach { rows += RowEntry(e.key) { it() } }
                else e.cells.chunked(cols).forEachIndexed { r, cells ->
                    rows += RowEntry(e.key?.let { "$it/$r" }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            cells.forEach { cell -> Box(Modifier.weight(1f)) { cell() } }
                            repeat(cols - cells.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        flush()

        val state = rememberLazyListState()
        val side = (maxWidth - inner) / 2
        WithScrollbar(state) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = state,
                contentPadding = PaddingValues(horizontal = side, vertical = pad),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                rows.forEach { row -> item(key = row.key) { row.content() } }
            }
        }
    }
}

/** Centers content and caps its width on large windows. */
@Composable
fun CenteredColumn(maxWidth: Dp = 760.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(if (LocalLayout.current.medium) 24.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

val LocalSheetHasTitle = staticCompositionLocalOf { false }

/** Detail pane: a bottom sheet on phones and a centered dialog on larger windows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalLayout.current.medium || Host.platform.isDesktop) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                Modifier.padding(32.dp).widthIn(max = 560.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                shadowElevation = 8.dp,
            ) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, LocalStrings.current("common.close")) }
                    }
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) { CompositionLocalProvider(LocalSheetHasTitle provides true) { content() } }
                }
            }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

/** Full-screen dialog on phones; a large centered panel on tablets and desktops. */
@Composable
fun PageDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val wide = LocalLayout.current.medium
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        if (wide) Surface(
            Modifier.padding(32.dp).widthIn(max = 820.dp).fillMaxWidth().fillMaxHeight(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.background,
            shadowElevation = 8.dp,
            content = content,
        ) else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}
