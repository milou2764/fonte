package com.fonte.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** Vrai quand la plateforme sait tirer une palette du fond d'écran (Android 12+). */
expect val supportsDynamicColors: Boolean

/** La palette dynamique du système, sombre ou claire, ou null si la plateforme n'en a pas. */
@Composable
expect fun dynamicColorScheme(dark: Boolean): ColorScheme?

/** Accorde les icônes des barres système (heure, batterie) au thème affiché. */
@Composable
expect fun applySystemBars(dark: Boolean)
