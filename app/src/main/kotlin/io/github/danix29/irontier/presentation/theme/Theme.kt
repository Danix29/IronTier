package io.github.danix29.irontier.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.danix29.irontier.R

/** AMOLED scheme: every full-screen role is #000000 so those pixels stay off. */
internal val AmoledColorScheme = darkColorScheme(
    primary = IronColors.Chalk,
    onPrimary = IronColors.Black,
    primaryContainer = IronColors.RaisedHigh,
    onPrimaryContainer = IronColors.Chalk,
    secondary = IronColors.Chalk,
    onSecondary = IronColors.Black,
    secondaryContainer = IronColors.RaisedHigh,
    onSecondaryContainer = IronColors.Chalk,
    background = IronColors.Black,
    onBackground = IronColors.Chalk,
    surface = IronColors.Black,
    onSurface = IronColors.Chalk,
    onSurfaceVariant = IronColors.ChalkMuted,
    surfaceTint = Color.Transparent,
    surfaceDim = IronColors.Black,
    surfaceContainerLowest = IronColors.Black,
    surfaceContainerLow = IronColors.Raised,
    surfaceContainer = IronColors.Raised,
    surfaceContainerHigh = IronColors.RaisedHigh,
    surfaceContainerHighest = IronColors.RaisedHigh,
    outline = IronColors.Edge,
    outlineVariant = IronColors.Edge,
    error = IronColors.Error,
    onError = IronColors.Black,
)

/** Condensed lettering, like the numbers cast on a plate. Only for figures and titles. */
private val Plate = FontFamily(Font(R.font.big_shoulders_bold, FontWeight.Bold))

private val Text = FontFamily(
    Font(R.font.instrument_sans_regular, FontWeight.Normal),
    Font(R.font.instrument_sans_bold, FontWeight.Bold),
)

private fun plate(size: Int) =
    TextStyle(fontFamily = Plate, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.1f).sp)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Text, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

internal val IronTypography = Typography(
    displayLarge = plate(88),
    displayMedium = plate(56),
    displaySmall = plate(44),
    headlineLarge = plate(38),
    headlineMedium = plate(32),
    headlineSmall = plate(26),
    titleLarge = plate(24),
    titleMedium = text(17, 24, FontWeight.Bold),
    titleSmall = text(15, 20, FontWeight.Bold),
    bodyLarge = text(17, 24),
    bodyMedium = text(15, 21),
    bodySmall = text(13, 18),
    labelLarge = text(16, 20, FontWeight.Bold),
    labelMedium = text(13, 16, FontWeight.Bold),
    labelSmall = text(12, 16),
)

@Composable
fun IronTierTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AmoledColorScheme, typography = IronTypography, content = content)
}
