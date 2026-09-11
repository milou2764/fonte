package com.fonte.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Accent « fonte chauffée » : orange sur fond quasi noir, lisible en salle. */
val Orange = Color(0xFFFF7A2F)
val Green = Color(0xFF4ADE80)
val Blue = Color(0xFF7FB4FF)

private val FonteColors = darkColorScheme(
    primary = Orange,
    onPrimary = Color(0xFF190E06),
    primaryContainer = Color(0xFF3D1F0C),
    onPrimaryContainer = Color(0xFFFFCBA7),
    secondary = Green,
    onSecondary = Color(0xFF04200F),
    secondaryContainer = Color(0xFF10321F),
    onSecondaryContainer = Color(0xFFB7F0CD),
    tertiary = Blue,
    onTertiary = Color(0xFF04182F),
    tertiaryContainer = Color(0xFF10263F),
    onTertiaryContainer = Color(0xFFC6DDFF),
    background = Color(0xFF0D0E10),
    onBackground = Color(0xFFECEDEF),
    surface = Color(0xFF0D0E10),
    onSurface = Color(0xFFECEDEF),
    surfaceVariant = Color(0xFF23262B),
    onSurfaceVariant = Color(0xFFB4B9C0),
    surfaceContainerLowest = Color(0xFF08090A),
    surfaceContainerLow = Color(0xFF141619),
    surfaceContainer = Color(0xFF17191D),
    surfaceContainerHigh = Color(0xFF1F2226),
    surfaceContainerHighest = Color(0xFF272B30),
    outline = Color(0xFF3B3F46),
    outlineVariant = Color(0xFF2A2E34),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0A0A)
)

private val FonteTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
)

/** L'app est volontairement sombre en permanence : lisible en salle, sans éblouir. */
@Composable
fun FonteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FonteColors,
        typography = FonteTypography,
        content = content
    )
}
