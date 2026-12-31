package com.app.deadlyloudmouthdice.phone

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.app.deadlyloudmouthdice.presentation.roll.Palette

/** Fixed amber identity (D-07): never follows the system theme or wallpaper colors. */
@Composable
fun DeadlyLoudmouthDicePhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PhoneColorScheme, typography = PhoneTypography, content = content)
}

private val PhoneColorScheme = darkColorScheme(
    primary = Color(Palette.AMBER),
    onPrimary = Color(Palette.SURFACE),
    tertiary = Color(Palette.SUCCESS_GREEN),
    error = Color(Palette.ERROR_RED),
    background = Color(Palette.BACKGROUND),
    onBackground = Color(Palette.ON_SURFACE),
    surface = Color(Palette.SURFACE),
    onSurface = Color(Palette.ON_SURFACE),
    surfaceVariant = Color(Palette.SURFACE_HIGH),
    onSurfaceVariant = Color(Palette.ON_SURFACE_VARIANT),
    surfaceContainer = Color(Palette.SURFACE),
    surfaceContainerHigh = Color(Palette.SURFACE_HIGH),
    outline = Color(Palette.OUTLINE),
    outlineVariant = Color(Palette.OUTLINE_VARIANT),
    inverseSurface = Color(Palette.ON_SURFACE),
    inverseOnSurface = Color(Palette.SURFACE),
)

// UI-SPEC Typography: only weights 400/700, so every M3 role defaulting to 500 becomes Bold.
private val PhoneTypography = Typography().let {
    it.copy(
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = it.titleSmall.copy(fontWeight = FontWeight.Bold),
        labelLarge = it.labelLarge.copy(fontWeight = FontWeight.Bold),
        labelMedium = it.labelMedium.copy(fontWeight = FontWeight.Bold),
        labelSmall = it.labelSmall.copy(fontWeight = FontWeight.Bold),
    )
}
