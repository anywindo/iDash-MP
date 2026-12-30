package space.arwndoprtma.ibooth.dash.data

import kotlin.math.abs
import kotlin.math.roundToInt

val HEX_COLOR = Regex("^#[0-9a-fA-F]{6}$")
const val BLACK = 0xFF000000.toInt()
const val WHITE = 0xFFFFFFFF.toInt()

private val NamedColors = mapOf(
    "black" to 0x000000, "darkgray" to 0x444444, "darkgrey" to 0x444444, "gray" to 0x888888, "grey" to 0x888888,
    "lightgray" to 0xCCCCCC, "lightgrey" to 0xCCCCCC, "white" to 0xFFFFFF, "red" to 0xFF0000, "green" to 0x008000,
    "lime" to 0x00FF00, "blue" to 0x0000FF, "yellow" to 0xFFFF00, "cyan" to 0x00FFFF, "aqua" to 0x00FFFF,
    "magenta" to 0xFF00FF, "fuchsia" to 0xFF00FF, "maroon" to 0x800000, "navy" to 0x000080, "olive" to 0x808000,
    "purple" to 0x800080, "silver" to 0xC0C0C0, "teal" to 0x008080, "orange" to 0xFFA500, "pink" to 0xFFC0CB,
    "gold" to 0xFFD700, "indigo" to 0x4B0082,
)

/** Parses CSS-style colors used by the dashboard (#rgb, #rrggbb, #rrggbbaa, rgb(), rgba()). */
fun parseCssColor(value: String?, fallback: Int = BLACK): Int {
    val v = value?.trim()?.lowercase().orEmpty()
    if (v.isEmpty()) return fallback
    if (v == "transparent") return 0
    return runCatching {
        if (v.startsWith("#")) {
            val h = v.drop(1)
            when (h.length) {
                3, 4 -> parseCssColor("#" + h.map { "$it$it" }.joinToString(""), fallback)
                6 -> (0xFF000000 or h.toLong(16)).toInt()
                8 -> {
                    val n = h.toLong(16)
                    (((n and 0xFF) shl 24) or (n shr 8)).toInt()
                }
                else -> fallback
            }
        } else if (v.startsWith("rgb")) {
            val parts = v.substringAfter('(').substringBefore(')').split(',', ' ', '/').filter { it.isNotBlank() }
            val r = parts[0].toFloat().roundToInt().coerceIn(0, 255)
            val g = parts[1].toFloat().roundToInt().coerceIn(0, 255)
            val b = parts[2].toFloat().roundToInt().coerceIn(0, 255)
            val a = parts.getOrNull(3)?.let { if (it.endsWith("%")) it.dropLast(1).toFloat() / 100 else it.toFloat() } ?: 1f
            ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24) or (r shl 16) or (g shl 8) or b
        } else NamedColors[v]?.let { BLACK or it } ?: fallback
    }.getOrDefault(fallback)
}

fun toHex(color: Int): String = "#" + (color and 0xFFFFFF).toString(16).padStart(6, '0')

fun colorToHsv(color: Int): FloatArray {
    val r = (color shr 16 and 0xFF) / 255f
    val g = (color shr 8 and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val d = max - minOf(r, g, b)
    val h = when {
        d == 0f -> 0f
        max == r -> 60 * (((g - b) / d + 6) % 6)
        max == g -> 60 * ((b - r) / d + 2)
        else -> 60 * ((r - g) / d + 4)
    }
    return floatArrayOf(h, if (max == 0f) 0f else d / max, max)
}

fun hsvToColor(h: Float, s: Float, v: Float): Int {
    val c = v * s
    val hp = (h % 360f) / 60f
    val x = c * (1 - abs(hp % 2 - 1))
    val (r, g, b) = when (hp.toInt()) {
        0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
    }
    fun ch(n: Float) = ((n + v - c) * 255).roundToInt().coerceIn(0, 255)
    return BLACK or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

