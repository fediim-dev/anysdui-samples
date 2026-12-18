package dev.fediim.anysdui.sample.thai.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Dark olive/sage Material 3 palette matching the Firebase After Hours #28 demo aesthetic. */
val BotanicalDarkColors =
    darkColorScheme(
        primary = Color(0xFFB8D0A1),
        onPrimary = Color(0xFF1A2611),
        primaryContainer = Color(0xFF334424),
        onPrimaryContainer = Color(0xFFD4ECBC),
        secondary = Color(0xFFC2CEB5),
        onSecondary = Color(0xFF2B3424),
        secondaryContainer = Color(0xFF3C4733),
        onSecondaryContainer = Color(0xFFDEEAC8),
        background = Color(0xFF0F120C),
        onBackground = Color(0xFFE4E6DF),
        surface = Color(0xFF0F120C),
        onSurface = Color(0xFFE4E6DF),
        surfaceVariant = Color(0xFF1C2118),
        onSurfaceVariant = Color(0xFFC2C9B9),
        surfaceContainerLowest = Color(0xFF0B0D09),
        surfaceContainerLow = Color(0xFF151911),
        surfaceContainer = Color(0xFF191D15),
        surfaceContainerHigh = Color(0xFF23281E),
        outline = Color(0xFF434A3C),
        outlineVariant = Color(0xFF2C3226),
    )

@Composable
fun BotanicalTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BotanicalDarkColors, content = content)
}
