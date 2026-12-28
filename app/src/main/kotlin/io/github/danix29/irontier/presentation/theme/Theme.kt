package io.github.danix29.irontier.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** AMOLED scheme: every full-screen role is #000000 so those pixels stay off. */
internal val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFFFFB300),
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color(0xFFECECEC),
    surface = Color.Black,
    onSurface = Color(0xFFECECEC),
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF202020),
)

@Composable
fun IronTierTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AmoledColorScheme, content = content)
}
