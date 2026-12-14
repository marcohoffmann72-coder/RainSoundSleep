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
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.rainsoundsleep.app.R

object Rain {
    val Night = Color(0xFF060A12)
    val Deep = Color(0xFF0B1424)
    // cards are frosted glass: the aurora behind shines softly through
    val Card = Color(0xB80E1626)
    val CardHigh = Color(0xFF17243C)
    val Line = Color(0x26DCE8FF)
    val Track = Color(0xFF26354F)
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

/** Manrope (SIL Open Font License): calm, round and modern – used everywhere in the app. */
val Manrope = FontFamily(
    Font(R.font.manrope_light, FontWeight.Light),
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

private val type = Typography().let { d ->
    fun TextStyle.m() = copy(fontFamily = Manrope)
    Typography(
        displayLarge = d.displayLarge.m(),
        displayMedium = d.displayMedium.m(),
        displaySmall = TextStyle(fontFamily = Manrope, fontSize = 34.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.8).sp),
        headlineLarge = d.headlineLarge.m(),
        headlineMedium = d.headlineMedium.m(),
        headlineSmall = TextStyle(fontFamily = Manrope, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleLarge = TextStyle(fontFamily = Manrope, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontFamily = Manrope, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = d.titleSmall.m().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontFamily = Manrope, fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = Manrope, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = d.bodySmall.m(),
        labelLarge = TextStyle(fontFamily = Manrope, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = d.labelMedium.m().copy(fontWeight = FontWeight.SemiBold),
        labelSmall = d.labelSmall.m().copy(fontWeight = FontWeight.SemiBold),
    )
}

/** The app's backdrop: deep night with a faint aurora of the rain colours (drawn once, cached). */
fun Modifier.auroraBackground(): Modifier = this.drawWithCache {
    val w = size.width
    val h = size.height
    val base = Brush.verticalGradient(listOf(Color(0xFF0C1730), Rain.Night, Color(0xFF05080F)))
    val teal = Brush.radialGradient(listOf(Color(0x2E4FD1B5), Color.Transparent), Offset(w * 0.05f, h * 0.02f), w * 0.95f)
    val blue = Brush.radialGradient(listOf(Color(0x335B8CFF), Color.Transparent), Offset(w * 0.95f, h * 0.12f), w * 1.0f)
    val violet = Brush.radialGradient(listOf(Color(0x1F9B7CFF), Color.Transparent), Offset(w * 0.6f, h * 0.55f), w * 0.9f)
    onDrawBehind {
        drawRect(base)
        drawRect(teal)
        drawRect(blue)
        drawRect(violet)
    }
}

/** Large panels: a little rounder than cards. */
val PanelShape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)

/**
 * Frosted glass over the rain: a dark, slightly blue veil that lets the lights behind shine through,
 * lighter at the top like real glass catching light, with a fine luminous edge.
 */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape, edge: Color = Color(0x40FFFFFF)): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(Color(0x8A1B2944), Color(0xC20A111E))))
    .background(Brush.radialGradient(listOf(Color(0x14FFFFFF), Color.Transparent), radius = 900f, center = Offset(0f, 0f)))
    .border(1.dp, Brush.verticalGradient(listOf(edge, edge.copy(alpha = edge.alpha * 0.25f))), shape)

@Composable
fun RainTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = type) {
        // light text everywhere, also inside containers with a transparent background
        CompositionLocalProvider(LocalContentColor provides Rain.Text, content = content)
    }
}
