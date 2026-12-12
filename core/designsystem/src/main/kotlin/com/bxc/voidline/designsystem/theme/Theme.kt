package com.bxc.voidline.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** VOIDLINE palette: monochrome. Color only for functional states. */
object Void {
    val Black = Color(0xFF000000)
    val Bg = Color(0xFF070707)
    val Panel = Color(0xFF0E0E0E)
    val PanelHi = Color(0xFF161616)
    val Line = Color(0xFF262626)
    val LineStrong = Color(0xFF3D3D3D)
    val Text = Color(0xFFEDEDED)
    val TextDim = Color(0xFF9C9C9C)
    val TextMuted = Color(0xFF5F5F5F)
    // Functional only
    val Ok = Color(0xFF5FBF7F)
    val Warn = Color(0xFFD9A93A)
    val Error = Color(0xFFE0574F)
    val Rec = Color(0xFFE0574F)
}

private val Mono = FontFamily.Monospace

val VoidTypography = Typography(
    displaySmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = 6.sp),
    headlineSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 20.sp, letterSpacing = 1.sp),
    titleMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 15.sp, letterSpacing = 1.sp),
    titleSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 1.5.sp),
    bodyLarge = TextStyle(fontFamily = Mono, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = Mono, fontSize = 13.sp),
    bodySmall = TextStyle(fontFamily = Mono, fontSize = 11.sp),
    labelLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 1.sp),
    labelMedium = TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.sp),
    labelSmall = TextStyle(fontFamily = Mono, fontSize = 10.sp, letterSpacing = 1.sp),
)

private val Scheme = darkColorScheme(
    primary = Void.Text,
    onPrimary = Void.Black,
    secondary = Void.TextDim,
    onSecondary = Void.Black,
    background = Void.Bg,
    onBackground = Void.Text,
    surface = Void.Panel,
    onSurface = Void.Text,
    surfaceVariant = Void.PanelHi,
    onSurfaceVariant = Void.TextDim,
    surfaceContainer = Void.Panel,
    surfaceContainerHigh = Void.PanelHi,
    surfaceContainerHighest = Void.PanelHi,
    outline = Void.LineStrong,
    outlineVariant = Void.Line,
    error = Void.Error,
)

@Composable
fun VoidlineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = VoidTypography, content = content)
}
