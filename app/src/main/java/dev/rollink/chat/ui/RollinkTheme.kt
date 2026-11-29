package dev.rollink.chat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

@Composable
fun RollinkTheme(darkTheme: Boolean = isSystemInDarkTheme(), fontScale: Float = 1f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    // Capture the scale once: reading it again after providing would compound on recomposition.
    val baseFontScale = remember { density.fontScale }
    val scaledDensity = remember(density.density, baseFontScale, fontScale) {
        Density(density.density, baseFontScale * fontScale)
    }
    CompositionLocalProvider(
        LocalPalette provides if (darkTheme) DarkPalette else LightPalette,
        // The app's text-size setting is a multiplier; the system font scale still applies.
        LocalDensity provides scaledDensity,
        content = content,
    )
}
