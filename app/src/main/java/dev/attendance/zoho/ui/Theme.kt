package dev.attendance.zoho.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Material 3 theme.
 *
 * On Android 12+ the scheme is derived from the user's wallpaper (dynamic
 * colour); older versions fall back to a fixed blue-seeded scheme so the app
 * still looks deliberate rather than defaulting to Compose's purple.
 */

private val Blue = Color(0xFF2F6BFF)

private val FallbackDark = darkColorScheme(
    primary = Color(0xFFAEC6FF),
    onPrimary = Color(0xFF002E69),
    primaryContainer = Color(0xFF00458F),
    onPrimaryContainer = Color(0xFFD8E2FF),
    secondary = Color(0xFFBFC6DC),
    tertiary = Color(0xFFDCBCE1),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44464F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    outline = Color(0xFF8F9099),
    outlineVariant = Color(0xFF44464F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val FallbackLight = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E2FF),
    onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF575E71),
    tertiary = Color(0xFF725572),
    background = Color(0xFFFAF9FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFFAF9FF),
    onSurface = Color(0xFF1A1B21),
    surfaceVariant = Color(0xFFE1E2EC),
    onSurfaceVariant = Color(0xFF44464F),
    outline = Color(0xFF757780),
    error = Color(0xFFBA1A1A),
)

/**
 * Whether the active scheme is dark.
 *
 * Derived from the scheme rather than the system setting, so semantic colours
 * follow whatever theme is actually in force.
 */
private val LocalIsDark = staticCompositionLocalOf { false }

/** Semantic colours M3 does not define, kept in one place. */
object StatusColors {
    val checkedIn = Color(0xFF12A150)
    val checkedInDark = Color(0xFF6FDD9A)
    val warning = Color(0xFFD97706)
    val warningDark = Color(0xFFFFB86B)

    @Composable
    fun inColor(): Color = if (LocalIsDark.current) checkedInDark else checkedIn

    @Composable
    fun warnColor(): Color = if (LocalIsDark.current) warningDark else warning
}

/**
 * @param theme "system" | "light" | "dark". Following the system is the
 *   default; the override exists because a phone set to switch at sunset
 *   should not force this app to switch with it.
 */
@Composable
fun AttendanceTheme(theme: String = "system", content: @Composable () -> Unit) {
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current

    val scheme = when {
        // Dynamic colour needs Android 12; it is the headline M3 feature.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> FallbackDark
        else -> FallbackLight
    }

    CompositionLocalProvider(LocalIsDark provides dark) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
