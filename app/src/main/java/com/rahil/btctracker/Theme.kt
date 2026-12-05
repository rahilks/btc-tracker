package com.rahil.btctracker

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

val Up = Color(0xFF16C784)
val Down = Color(0xFFEA3943)
val BtcOrange = Color(0xFFF7931A)

val DarkColors: ColorScheme = darkColorScheme(
    primary = BtcOrange,
    onPrimary = Color.Black,
    background = Color(0xFF0E1117),
    onBackground = Color.White,
    surface = Color(0xFF0E1117),
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFF9AA0A6),
    outline = Color(0xFF5F6368),
    secondaryContainer = Color(0xFF2A2F3A),
    onSecondaryContainer = Color.White,
)

val LightColors: ColorScheme = lightColorScheme(
    primary = BtcOrange,
    onPrimary = Color.Black,
    background = Color.White,
    onBackground = Color(0xFF111418),
    surface = Color.White,
    onSurface = Color(0xFF111418),
    onSurfaceVariant = Color(0xFF5F6368),
    outline = Color(0xFFB0B4BA),
    secondaryContainer = Color(0xFFE6E8EC),
    onSecondaryContainer = Color(0xFF111418),
)

/** The user's theme choice; [SYSTEM] follows the phone's setting. */
enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    fun isDark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/** Saves the theme choice across launches. */
class ThemePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() = prefs.getString(KEY, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        set(value) = prefs.edit().putString(KEY, value.name).apply()

    private companion object {
        const val KEY = "theme_mode"
    }
}

@Composable
fun BtcTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

/** Sun in dark mode (tap for light), moon in light mode (tap for dark). */
@Composable
fun ThemeToggleButton(dark: Boolean, onToggle: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val bg = MaterialTheme.colorScheme.background
    val label = if (dark) "Switch to light mode" else "Switch to dark mode"
    IconButton(
        onClick = onToggle,
        modifier = Modifier
            .size(36.dp)
            .testTag("theme_toggle")
            .semantics { contentDescription = label },
    ) {
        Canvas(Modifier.size(20.dp)) {
            val c = center
            val r = size.minDimension / 2
            if (dark) {
                drawCircle(tint, radius = r * 0.42f, center = c)
                repeat(8) { i ->
                    val a = Math.toRadians(i * 45.0)
                    val from = Offset(c.x + (r * 0.62f * cos(a)).toFloat(), c.y + (r * 0.62f * sin(a)).toFloat())
                    val to = Offset(c.x + (r * 0.95f * cos(a)).toFloat(), c.y + (r * 0.95f * sin(a)).toFloat())
                    drawLine(tint, from, to, strokeWidth = r * 0.14f, cap = StrokeCap.Round)
                }
            } else {
                // Crescent: a disc with an offset disc of background colour cut out of it.
                drawCircle(tint, radius = r * 0.8f, center = c)
                drawCircle(bg, radius = r * 0.68f, center = Offset(c.x + r * 0.42f, c.y - r * 0.3f))
            }
        }
    }
}
