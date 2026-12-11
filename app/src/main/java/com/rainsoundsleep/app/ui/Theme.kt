package com.rainsoundsleep.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Rain {
    val Night = Color(0xFF060A12)
    val Deep = Color(0xFF0B1424)
    val Card = Color(0xFF111C30)
    val CardHigh = Color(0xFF17243C)
    val Line = Color(0xFF22314D)
    val Drop = Color(0xFF6FA8FF)
    val DropSoft = Color(0xFF9CC3FF)
    val Storm = Color(0xFFB59CFF)
    val Bolt = Color(0xFFFFD27A)
    val Text = Color(0xFFE6ECF7)
    val TextDim = Color(0xFF9AA7BE)
    val Glass = Color(0x99101A2E)
    val GlassLine = Color(0x33FFFFFF)
    val Calm = Color(0xFF7FD6C2)
    val background = Brush.verticalGradient(listOf(Color(0xFF0D1830), Night, Night))
}

private val colors = darkColorScheme(
    primary = Rain.Drop,
    onPrimary = Color(0xFF04122B),
    primaryContainer = Color(0xFF1C3460),
    onPrimaryContainer = Rain.DropSoft,
    secondary = Rain.Storm,
    onSecondary = Color(0xFF1B1036),
    secondaryContainer = Color(0xFF2E2552),
    onSecondaryContainer = Color(0xFFE2D9FF),
    tertiary = Rain.Bolt,
    background = Rain.Night,
    onBackground = Rain.Text,
    surface = Rain.Deep,
    onSurface = Rain.Text,
    surfaceVariant = Rain.Card,
    onSurfaceVariant = Rain.TextDim,
    surfaceContainer = Rain.Card,
    surfaceContainerHigh = Rain.CardHigh,
    surfaceContainerHighest = Color(0xFF1D2B46),
    surfaceContainerLow = Color(0xFF0E1829),
    outline = Rain.Line,
    outlineVariant = Color(0xFF1A2740),
)

private val type = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun RainTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = type) {
        // light text everywhere, also inside containers with a transparent background
        CompositionLocalProvider(LocalContentColor provides Rain.Text, content = content)
    }
}
