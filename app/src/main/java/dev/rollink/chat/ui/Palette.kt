@file:Suppress("MagicNumber")

package dev.rollink.chat.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Every color the chat UI needs. A single palette object keeps the WhatsApp-like
 * look consistent and avoids pulling in a Material theme engine.
 */
@Immutable
data class Palette(
    val brand: Color,
    val brandDeep: Color,
    val textOnBrand: Color,
    val background: Color,
    val bubbleIn: Color,
    val bubbleOut: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val composer: Color,
    val icon: Color,
    val divider: Color,
    val dateChip: Color,
    val danger: Color,
    val warning: Color,
    val online: Color,
    val tick: Color,
    val scrim: Color,
    val link: Color,
)

val LightPalette = Palette(
    brand = Color(0xFF008069),
    brandDeep = Color(0xFF006B5A),
    textOnBrand = Color(0xFFFFFFFF),
    background = Color(0xFFEFEAE2),
    bubbleIn = Color(0xFFFFFFFF),
    bubbleOut = Color(0xFFD9FDD3),
    textPrimary = Color(0xFF111B21),
    textSecondary = Color(0xFF5A6972),
    composer = Color(0xFFFFFFFF),
    icon = Color(0xFF54656F),
    // #E9EDEF is invisible on the beige list background (#EFEAE2): it must be darker.
    divider = Color(0xFFCFC7B9),
    dateChip = Color(0xFFFFFFFF),
    danger = Color(0xFFC62828),
    warning = Color(0xFFFFB74D),
    online = Color(0xFF25D366),
    tick = Color(0xFF53BDEB),
    scrim = Color(0x66000000),
    link = Color(0xFF00695C),
)

val DarkPalette = Palette(
    brand = Color(0xFF1F2C34),
    brandDeep = Color(0xFF111B21),
    textOnBrand = Color(0xFFE9EDEF),
    background = Color(0xFF0B141A),
    bubbleIn = Color(0xFF202C33),
    bubbleOut = Color(0xFF005C4B),
    textPrimary = Color(0xFFE9EDEF),
    textSecondary = Color(0xFFB5CAD8),
    composer = Color(0xFF1F2C34),
    icon = Color(0xFF8696A0),
    divider = Color(0xFF2A3942),
    dateChip = Color(0xFF182229),
    danger = Color(0xFFFF8A80),
    warning = Color(0xFFFFB74D),
    online = Color(0xFF25D366),
    tick = Color(0xFF53BDEB),
    scrim = Color(0x99000000),
    link = Color(0xFF53BDEB),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }
