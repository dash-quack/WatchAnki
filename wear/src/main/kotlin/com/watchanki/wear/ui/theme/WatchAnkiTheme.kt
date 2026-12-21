package com.watchanki.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

object WatchAnkiColors {
    val SurfaceCanvas = Color(0xFF000000)
    val SurfaceCard = Color(0xFF141619)
    val SurfaceSubtle = Color(0xFF1E2228)
    val AccentPrimary = Color(0xFF4F9CF9)
    val TextPrimary = Color(0xFFF5F7FA)
    val TextFurigana = Color(0xFF9AA4B2)

    val SemanticGood = Color(0xFF22C55E)
    val SemanticGoodContainer = Color(0xFF122D1E)

    val SemanticAgain = Color(0xFFEF4444)
    val SemanticAgainContainer = Color(0xFF321417)

    val SemanticHard = Color(0xFFF59E0B)
    val SemanticHardContainer = Color(0xFF33240C)

    val SemanticEasy = Color(0xFF38BDF8)
    val SemanticEasyContainer = Color(0xFF0D2838)
}

private val WatchAnkiColorScheme = ColorScheme(
    primary = WatchAnkiColors.AccentPrimary,
    onPrimary = Color(0xFF001A38),
    primaryContainer = Color(0xFF132C4A),
    onPrimaryContainer = WatchAnkiColors.TextPrimary,
    secondary = WatchAnkiColors.SemanticGood,
    onSecondary = Color(0xFF05210F),
    secondaryContainer = WatchAnkiColors.SemanticGoodContainer,
    onSecondaryContainer = WatchAnkiColors.TextPrimary,
    tertiary = WatchAnkiColors.SemanticEasy,
    onTertiary = Color(0xFF041D29),
    tertiaryContainer = WatchAnkiColors.SemanticEasyContainer,
    onTertiaryContainer = WatchAnkiColors.TextPrimary,
    background = WatchAnkiColors.SurfaceCanvas,
    onBackground = WatchAnkiColors.TextPrimary,
    surfaceContainer = WatchAnkiColors.SurfaceCard,
    surfaceContainerLow = WatchAnkiColors.SurfaceCanvas,
    surfaceContainerHigh = WatchAnkiColors.SurfaceSubtle,
    onSurface = WatchAnkiColors.TextPrimary,
    onSurfaceVariant = WatchAnkiColors.TextFurigana,
    error = WatchAnkiColors.SemanticAgain,
    onError = Color(0xFF3B080C),
    errorContainer = WatchAnkiColors.SemanticAgainContainer,
    onErrorContainer = WatchAnkiColors.TextPrimary,
)

@Composable
fun WatchAnkiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WatchAnkiColorScheme,
        content = content,
    )
}
