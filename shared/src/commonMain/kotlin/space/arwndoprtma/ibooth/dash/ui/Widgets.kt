package space.arwndoprtma.ibooth.dash.ui

import space.arwndoprtma.ibooth.dash.data.BLACK
import space.arwndoprtma.ibooth.dash.data.WHITE
import space.arwndoprtma.ibooth.dash.data.colorToHsv
import space.arwndoprtma.ibooth.dash.data.hsvToColor
import space.arwndoprtma.ibooth.dash.data.fixed
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import space.arwndoprtma.ibooth.dash.platform.LocalPlatform
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import space.arwndoprtma.ibooth.dash.data.HEX_COLOR
import space.arwndoprtma.ibooth.dash.data.Images
import space.arwndoprtma.ibooth.dash.data.parseCssColor
import space.arwndoprtma.ibooth.dash.data.toHex
import kotlin.math.roundToInt

fun cssColor(value: String?, fallback: Color = Color.Black): Color =
    if (value.isNullOrBlank()) fallback else Color(parseCssColor(value, BLACK))

private val Swatches = listOf(
    "#ffffff", "#000000", "#111827", "#0f172a", "#6d28d9", "#6366f1", "#ec4899",
    "#ef4444", "#f59e0b", "#10b981", "#06b6d4", "#3b82f6",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorField(label: String, value: String, onChange: (String) -> Unit, allowEmpty: Boolean = false, placeholder: String? = null) {
    val t = LocalStrings.current
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (!value.equals(text, true)) text = value }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it.take(32)
            if (HEX_COLOR.matches(text) || (allowEmpty && text.isEmpty())) onChange(text)
        },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        isError = !(HEX_COLOR.matches(text) || (allowEmpty && text.isEmpty()) || text.startsWith("rgb")),
        leadingIcon = {
            Box(
                Modifier.padding(start = 8.dp).size(28.dp).clip(CircleShape)
                    .background(cssColor(value, Color.Transparent))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { open = true },
            )
        },
        modifier = Modifier.fillMaxWidth().trackInputFocus(),
    )
    if (open) {
        val initial = remember { colorToHsv(parseCssColor(value, WHITE)) }
        var h by remember { mutableStateOf(initial[0]) }
        var s by remember { mutableStateOf(initial[1]) }
        var v by remember { mutableStateOf(initial[2]) }
        val current = hsvToColor(h, s, v)
        FormDialog(label, t("common.save"), onConfirm = { onChange(toHex(current)); open = false }, onDismiss = { open = false }) {
            Box(Modifier.fillMaxWidth().size(48.dp).clip(MaterialTheme.shapes.small).background(Color(current)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Swatches.forEach { sw ->
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(cssColor(sw))
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable {
                                val hsv = colorToHsv(parseCssColor(sw))
                                h = hsv[0]; s = hsv[1]; v = hsv[2]
                            },
                    )
                }
            }
            LabeledSlider(t("mobile.hue"), h, 0f..360f, "${h.roundToInt()}°") { h = it }
            LabeledSlider(t("mobile.saturation"), s, 0f..1f, "${(s * 100).roundToInt()}%") { s = it }
            LabeledSlider(t("mobile.brightness"), v, 0f..1f, "${(v * 100).roundToInt()}%") { v = it }
            if (allowEmpty) androidx.compose.material3.TextButton(onClick = { onChange(""); open = false }) {
                Text(placeholder ?: t("editor.inspector.none"))
            }
        }
    }
}

@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onDone: (() -> Unit)? = null, onChange: (Float) -> Unit) {
    Column {
        Row {
            Muted(label, Modifier.weight(1f))
            Text(display, style = MaterialTheme.typography.labelMedium)
        }
        Slider(value.coerceIn(range), onChange, valueRange = range, onValueChangeFinished = onDone, modifier = Modifier.trackInputFocus())
    }
}

/** Numeric input that keeps the user's raw text while typing. */
@Composable
fun DecimalField(
    label: String,
    value: Double,
    onChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    min: Double = -100_000.0,
    max: Double = 100_000.0,
    integer: Boolean = false,
) {
    var text by remember { mutableStateOf(formatDecimal(value)) }
    LaunchedEffect(value) { if (text.replace(',', '.').toDoubleOrNull() != value) text = formatDecimal(value) }
    Field(
        text,
        { raw ->
            val clean = raw.replace(',', '.').filter { it.isDigit() || it == '-' || (!integer && it == '.') }.take(10)
            text = clean
            clean.toDoubleOrNull()?.takeIf { it in min..max }?.let(onChange)
        },
        label,
        modifier.onFocusChanged { state ->
            if (!state.isFocused) {
                val parsed = text.toDoubleOrNull()
                if (parsed != null && parsed !in min..max) onChange(parsed.coerceIn(min, max))
                text = formatDecimal(parsed?.coerceIn(min, max) ?: value)
            }
        },
        keyboard = if (integer) KeyboardType.Number else KeyboardType.Decimal,
    )
}

/** Renders http, data URL, or bundled dashboard images. */
@Composable
fun SourceImage(src: String?, modifier: Modifier, scale: ContentScale = ContentScale.Fit, description: String? = null) {
    if (src.isNullOrBlank()) return
    if (src.startsWith("http")) {
        AsyncImage(model = src, contentDescription = description, contentScale = scale, modifier = modifier)
        return
    }
    var bitmap by remember(src) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(src) {
        bitmap = try { Images.load(src, 1280) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it, description, Modifier.fillMaxSize(), contentScale = scale) }
    }
}

@Composable
fun Padded(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}
