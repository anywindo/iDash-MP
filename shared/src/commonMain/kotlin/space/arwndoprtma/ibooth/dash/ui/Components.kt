package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.ui.input.pointer.pointerHoverIcon
import space.arwndoprtma.ibooth.dash.data.nowMillis
import space.arwndoprtma.ibooth.dash.platform.Host
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun toneColor(tone: Tone): Color {
    val s = LocalStatus.current
    return when (tone) {
        Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
        Tone.Ok -> s.ok
        Tone.Warn -> s.warn
        Tone.Err -> s.err
        Tone.Accent -> MaterialTheme.colorScheme.onPrimaryContainer
    }
}

@Composable
fun toneBackground(tone: Tone): Color {
    val s = LocalStatus.current
    return when (tone) {
        Tone.Neutral -> MaterialTheme.colorScheme.surfaceVariant
        Tone.Ok -> s.okBg
        Tone.Warn -> s.warnBg
        Tone.Err -> s.errBg
        Tone.Accent -> MaterialTheme.colorScheme.primaryContainer
    }
}

@Composable
fun Pill(text: String, tone: Tone = Tone.Neutral) {
    Text(
        text,
        color = toneColor(tone),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier.background(toneBackground(tone), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun Dot(tone: Tone) {
    Box(Modifier.size(8.dp).background(if (tone == Tone.Neutral) MaterialTheme.colorScheme.outline else toneColor(tone), CircleShape))
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(
        text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, border = border) { Column(content = content) }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, border = border) { Column(content = content) }
    }
}

@Composable
fun Section(
    title: String,
    action: String? = null,
    onAction: () -> Unit = {},
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (action != null) {
                Text(
                    action,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = onAction).padding(4.dp),
                )
            }
        }
        Panel(content = content)
        if (footer != null) Muted(footer, Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun ItemRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTone: Tone = Tone.Neutral,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick).handCursor() else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        if (icon != null) Icon(icon, null, tint = toneColor(iconTone), modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) Muted(subtitle)
        }
        trailing?.invoke()
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, enabled: Boolean = true) {
    ItemRow(title, subtitle, onClick = if (enabled) ({ onChange(!checked) }) else null) {
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    prefix: String? = null,
    suffix: String? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    lines: Int = 1,
    placeholder: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth().trackInputFocus(),
        singleLine = lines == 1,
        minLines = lines,
        maxLines = if (lines == 1) 1 else lines * 3,
        enabled = enabled,
        supportingText = hint?.let { { Text(it) } },
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        trailingIcon = trailing,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    hint: String? = null,
    prefix: String? = null,
    suffix: String? = null,
) = Field(
    value,
    { onChange(it.filter(Char::isDigit).take(9)) },
    label,
    hint = hint,
    keyboard = KeyboardType.Number,
    prefix = prefix,
    suffix = suffix,
)

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().trackInputFocus(),
    )
}

@Composable
fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    ScrollRow {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

/** Horizontally scrolling row on touch; wraps on desktop, where horizontal scrolling is awkward with a mouse. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScrollRow(content: @Composable () -> Unit) {
    if (Host.platform.isDesktop) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

fun Modifier.handCursor(): Modifier = if (Host.platform.isDesktop) pointerHoverIcon(PointerIcon.Hand) else this

@Composable
fun <T> Picker(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
            Column(Modifier.weight(1f)) {
                Muted(label)
                Text(options.firstOrNull { it.first == selected }?.second.orEmpty(), color = MaterialTheme.colorScheme.onSurface)
            }
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); open = false })
            }
        }
    }
}

@Composable
fun FormDialog(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalStrings.current
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = enabled && !busy) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(confirm, color = if (destructive && enabled) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(t("common.cancel")) } },
    )
}

@Composable
fun EmptyState(title: String, subtitle: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) Muted(subtitle)
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    val t = LocalStrings.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(t("error.title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Muted(message)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) { Text(t("common.retry")) }
    }
}

@Composable
fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** Loads screen data, refreshes after mutations, and optionally polls while visible. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T : Any> Loadable(
    vm: AppViewModel,
    key: Any? = Unit,
    pollMillis: Long = 0,
    live: Set<String> = emptySet(),
    load: suspend () -> T,
    content: @Composable (T) -> Unit,
) {
    var data by remember(key) { mutableStateOf<T?>(null) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var refreshing by remember(key) { mutableStateOf(false) }
    var manual by remember(key) { mutableIntStateOf(0) }
    val loader by rememberUpdatedState(load)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val poll by rememberUpdatedState(pollMillis)
    val tables by rememberUpdatedState(live)

    LaunchedEffect(key, manual, vm.revision) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                try {
                    data = loader()
                    error = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val message = vm.describe(e)
                    if (data == null) error = message else if (refreshing) vm.toast(message)
                } finally {
                    refreshing = false
                }
                val started = nowMillis()
                while (true) {
                    val changed = withTimeoutOrNull(1_000) { vm.changes.first { it in tables } }
                    if (changed != null) break
                    if (poll > 0 && nowMillis() - started >= poll) break
                }
            }
        }
    }

    val current = data
    when {
        current != null && Host.platform.isDesktop -> Box(Modifier.fillMaxSize()) { content(current) }
        current != null -> PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true; manual++ },
            modifier = Modifier.fillMaxSize(),
        ) { content(current) }
        error != null -> ErrorState(error!!) { error = null; manual++ }
        else -> LoadingState()
    }
}

