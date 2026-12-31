package com.app.deadlyloudmouthdice.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import com.app.deadlyloudmouthdice.presentation.roll.Palette

/**
 * Custom `success` color for the verify-valid status (#6DD58C).
 *
 * Wear M3 has NO success token in its `colorScheme` — mapped onto `tertiary` in
 * [DeadlyLoudmouthDiceColorScheme] below, but kept as its own val since call sites predate
 * the re-skin and reference the color directly. The ceremony's verify-valid state needs
 * a positive/green channel alongside the icon + text
 * (VERIFY-02: status is never color alone), so it is defined once here. `error`
 * (verify-invalid) already exists in the M3 scheme and is used directly.
 *
 * Contrast: #6DD58C on the OLED-black (#000000) / surfaceContainer (#1C1B1F)
 * backgrounds clears the ≥ 4.5:1 threshold (UI-SPEC Color / Accessibility Contract).
 */
val SuccessGreen: Color = Color(Palette.SUCCESS_GREEN)

/**
 * Custom accent color reserved SOLELY for the revealed/tumbling die numeral
 * (UX-02 re-skin — UI-SPEC "Accent budget" rule). Never re-hardcode `0xFFFFD740`
 * inline anywhere else — reference this val at the call site instead.
 *
 * Contrast: #FFD740 on the OLED-black (#000000) background clears >= 14:1, and on
 * surfaceContainer (#1C1B1F) clears >= 12:1 — both well above the >= 4.5:1 WCAG AA
 * threshold (UI-SPEC Color / Accessibility Contract), proven by [ThemeContrastTest].
 * Distinct from [SuccessGreen] and the M3 `error` token so the numeral accent can
 * never be mistaken for a verify-valid/invalid verdict color.
 */
val HighlightAmber: Color = Color(Palette.AMBER)

/**
 * UX-02 re-skin ColorScheme — overrides only the roles the visual-identity kit locks
 * (primary/tertiary/error/background/surface family + on-* neutrals); every other role
 * (secondary, containers, dims) is left at the Wear M3 library default because the kit
 * deliberately introduces no hue beyond the four already-proven tones (see
 * [ThemeContrastTest] for the WCAG contrast proof of each hex below).
 */
private val DeadlyLoudmouthDiceColorScheme = ColorScheme(
    primary = HighlightAmber,
    onPrimary = Color(Palette.SURFACE),
    tertiary = SuccessGreen,
    error = Color(Palette.ERROR_RED),
    background = Color(Palette.BACKGROUND),
    onBackground = Color(Palette.ON_SURFACE),
    surfaceContainer = Color(Palette.SURFACE),
    surfaceContainerHigh = Color(Palette.SURFACE_HIGH),
    onSurface = Color(Palette.ON_SURFACE),
    onSurfaceVariant = Color(Palette.ON_SURFACE_VARIANT),
    outline = Color(Palette.OUTLINE),
    outlineVariant = Color(Palette.OUTLINE_VARIANT),
)

@Composable
fun DeadlyLoudmouthDiceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DeadlyLoudmouthDiceColorScheme,
        content = content,
    )
}
