package space.arwndoprtma.ibooth.dash.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class StatusColors(val ok: Color, val okBg: Color, val warn: Color, val warnBg: Color, val err: Color, val errBg: Color)

private val LightStatus = StatusColors(
    Color(0xFF18623F), Color(0xFFEFFAF5), Color(0xFF844515), Color(0xFFFEF7EB), Color(0xFFAA182F), Color(0xFFFEF2F4),
)
private val DarkStatus = StatusColors(
    Color(0xFF94DBBA), Color(0xFF152820), Color(0xFFEDC682), Color(0xFF2E2014), Color(0xFFF797A9), Color(0xFF32151B),
)

private val Light = lightColorScheme(
    primary = Color(0xFF6000FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3ECFF),
    onPrimaryContainer = Color(0xFF4D00CC),
    secondary = Color(0xFF4D00CC),
    secondaryContainer = Color(0xFFF3ECFF),
    onSecondaryContainer = Color(0xFF4D00CC),
    background = Color(0xFFF7F7FA),
    onBackground = Color(0xFF111118),
    surface = Color.White,
    onSurface = Color(0xFF111118),
    surfaceVariant = Color(0xFFF1F1F6),
    onSurfaceVariant = Color(0xFF5A5A6E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF7F7FA),
    surfaceContainerHighest = Color(0xFFF1F1F6),
    outline = Color(0xFFD2D2DF),
    outlineVariant = Color(0xFFE6E6EE),
    error = Color(0xFFE11D48),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8F52FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF23005C),
    onPrimaryContainer = Color(0xFFC6A3FF),
    secondary = Color(0xFFC6A3FF),
    secondaryContainer = Color(0xFF23005C),
    onSecondaryContainer = Color(0xFFC6A3FF),
    background = Color(0xFF0C0C10),
    onBackground = Color(0xFFF4F4F8),
    surface = Color(0xFF14141A),
    onSurface = Color(0xFFF4F4F8),
    surfaceVariant = Color(0xFF1B1B24),
    onSurfaceVariant = Color(0xFF9898AD),
    surfaceContainerLowest = Color(0xFF0C0C10),
    surfaceContainerLow = Color(0xFF14141A),
    surfaceContainer = Color(0xFF14141A),
    surfaceContainerHigh = Color(0xFF1B1B24),
    surfaceContainerHighest = Color(0xFF1B1B24),
    outline = Color(0xFF36364A),
    outlineVariant = Color(0xFF262634),
    error = Color(0xFFFB7185),
)

val LocalStatus = staticCompositionLocalOf { LightStatus }
val LocalDark = staticCompositionLocalOf { false }

@Composable
fun IDashTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStatus provides if (dark) DarkStatus else LightStatus, LocalDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            shapes = Shapes(
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(16.dp),
            ),
            content = content,
        )
    }
}
