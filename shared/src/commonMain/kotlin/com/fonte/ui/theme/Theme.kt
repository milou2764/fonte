package com.fonte.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.fonte.data.Appearance
import com.fonte.data.Repo
import com.fonte.platform.applySystemBars
import com.fonte.platform.dynamicColorScheme

/** Accent « fonte chauffée » : orange sur fond quasi noir, lisible en salle. */
val Orange = Color(0xFFFF7A2F)
val Green = Color(0xFF4ADE80)
val Blue = Color(0xFF7FB4FF)

private val FonteDark = darkColorScheme(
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

/**
 * Le même caractère en clair : fond blanc cassé chaud, cartes à peine plus foncées,
 * orange et vert assombris pour rester lisibles sur du clair.
 */
private val FonteLight = lightColorScheme(
    primary = Color(0xFFD9581A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC8),
    onPrimaryContainer = Color(0xFF3D1F0C),
    secondary = Color(0xFF1E8F4E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDEFD9),
    onSecondaryContainer = Color(0xFF07331A),
    tertiary = Color(0xFF2F6FCF),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6E4FF),
    onTertiaryContainer = Color(0xFF0B2A57),
    background = Color(0xFFF8F6F3),
    onBackground = Color(0xFF1B1B1D),
    surface = Color(0xFFF8F6F3),
    onSurface = Color(0xFF1B1B1D),
    surfaceVariant = Color(0xFFE6E2DD),
    onSurfaceVariant = Color(0xFF5B5E66),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1EEEA),
    surfaceContainer = Color(0xFFECE8E3),
    surfaceContainerHigh = Color(0xFFE4DFD9),
    surfaceContainerHighest = Color(0xFFDBD5CE),
    outline = Color(0xFFB9B4AD),
    outlineVariant = Color(0xFFD6D1CA),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF)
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

/**
 * Le réglage d'apparence en vigueur, lu dans le profil au démarrage et changé
 * depuis l'écran Profil : l'app se repeint aussitôt, sans redémarrer.
 */
object Look {
    var appearance by mutableStateOf(Appearance.SYSTEME)
    var dynamicColors by mutableStateOf(false)

    fun load() {
        val profile = Repo.profile()
        appearance = profile.appearance
        dynamicColors = profile.dynamicColors
    }
}

/** Sombre par défaut, clair si l'usager le demande ou si son téléphone l'est. */
@Composable
fun FonteTheme(content: @Composable () -> Unit) {
    val dark = when (Look.appearance) {
        Appearance.SYSTEME -> isSystemInDarkTheme()
        Appearance.SOMBRE -> true
        Appearance.CLAIR -> false
    }
    val scheme = (if (Look.dynamicColors) dynamicColorScheme(dark) else null)
        ?: if (dark) FonteDark else FonteLight
    applySystemBars(dark)
    MaterialTheme(
        colorScheme = scheme,
        typography = FonteTypography,
        content = content
    )
}
