package ca.cstjean.pokeledger.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Colors of one theme variant, named as in the mock-ups of the first client meeting
 * (Fond, Panneau, Champs et cartes, Accent, Texte). [textMuted], [onAccent] and [error] complete them.
 * [accentText] is the accent used for text and focus marks: it keeps a contrast of at least 4.5:1
 * (WCAG AA) on [background], [panel] and [field], which [accent] does not.
 */
data class ThemePalette(
    val background: Color,
    val panel: Color,
    val field: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val text: Color,
    val textMuted: Color,
    val error: Color
)

val EeveeLight = ThemePalette(
    background = Color(0xFFFAF5EE),
    panel = Color(0xFFF1E6D6),
    field = Color(0xFFE3C9A3),
    accent = Color(0xFFC99A64),
    onAccent = Color(0xFF2E2013),
    accentText = Color(0xFF6E4520),
    text = Color(0xFF2E2013),
    textMuted = Color(0xFF5E4A36),
    error = Color(0xFF9C2A1C)
)

val EeveeDark = ThemePalette(
    background = Color(0xFF1E1610),
    panel = Color(0xFF2A1F16),
    field = Color(0xFF3A2B1E),
    accent = Color(0xFF7A5636),
    onAccent = Color(0xFFF6EEE3),
    accentText = Color(0xFFE0B07A),
    text = Color(0xFFF6EEE3),
    textMuted = Color(0xFFCDBBA6),
    error = Color(0xFFFFB4AB)
)
