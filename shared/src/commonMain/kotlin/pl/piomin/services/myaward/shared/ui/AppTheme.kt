package pl.piomin.services.myaward.shared.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The only place with colour and size literals. Screens read [MaterialTheme] and [AppDimensions]
 * and never hard-code either, so a rebrand or an accessibility change is a one-file edit.
 */
object AppDimensions {
    /** Minimum height and width of anything the user taps (48dp, the platform accessibility guideline). */
    val minTouchTarget: Dp = 48.dp
    val spacingSmall: Dp = 8.dp
    val spacingMedium: Dp = 16.dp
    val spacingLarge: Dp = 24.dp
    val progressIndicatorSize: Dp = 20.dp
    val progressStrokeWidth: Dp = 2.dp
}

private val LightColors: ColorScheme =
    lightColorScheme(
        primary = Color(0xFF0B5FA5),
        onPrimary = Color(0xFFFFFFFF),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF1A1C1E),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1A1C1E),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
    )

private val DarkColors: ColorScheme =
    darkColorScheme(
        primary = Color(0xFF9CCBFF),
        onPrimary = Color(0xFF00315C),
        background = Color(0xFF101418),
        onBackground = Color(0xFFE0E2E8),
        surface = Color(0xFF101418),
        onSurface = Color(0xFFE0E2E8),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
    )

/** Material 3 theme with one light and one dark scheme, chosen by the system setting. */
@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
