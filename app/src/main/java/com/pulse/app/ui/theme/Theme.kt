package com.pulse.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object PulseColors {
    val Indigo = Color(0xFF5B5BFF)
    val IndigoDeep = Color(0xFF2D2D9B)
    val Coral = Color(0xFFFF6B6B)
    val Amber = Color(0xFFFFB454)
    val Ink = Color(0xFF101116)
    val Paper = Color(0xFFF7F7FC)
    val Mist = Color(0xFFEDEEF6)
}

private val LightColors = lightColorScheme(
    primary = PulseColors.Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E7FF),
    onPrimaryContainer = Color(0xFF16164D),
    secondary = PulseColors.Coral,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE5E2),
    onSecondaryContainer = Color(0xFF4A0D0D),
    tertiary = Color(0xFF0F8A72),
    onTertiary = Color.White,
    background = PulseColors.Paper,
    onBackground = Color(0xFF111219),
    surface = Color.White,
    onSurface = Color(0xFF111219),
    surfaceVariant = Color(0xFFF0F1F8),
    onSurfaceVariant = Color(0xFF5F6272),
    outline = Color(0xFFB8BBCB),
    outlineVariant = Color(0xFFE3E5EF),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9A9FF),
    onPrimary = Color(0xFF0E0E46),
    primaryContainer = Color(0xFF2B2B7A),
    onPrimaryContainer = Color(0xFFE3E3FF),
    secondary = Color(0xFFFF9B9B),
    onSecondary = Color(0xFF4B0C10),
    secondaryContainer = Color(0xFF631D22),
    onSecondaryContainer = Color(0xFFFFDAD9),
    tertiary = Color(0xFF6EDBC0),
    onTertiary = Color(0xFF00382C),
    background = Color(0xFF0B0C11),
    onBackground = Color(0xFFF0F1F7),
    surface = Color(0xFF13151C),
    onSurface = Color(0xFFF0F1F7),
    surfaceVariant = Color(0xFF1D202A),
    onSurfaceVariant = Color(0xFFA9ADBC),
    outline = Color(0xFF55596A),
    outlineVariant = Color(0xFF2C303D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val PulseTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val PulseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PulseTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = PulseTypography,
        shapes = PulseShapes,
        content = content,
    )
}
