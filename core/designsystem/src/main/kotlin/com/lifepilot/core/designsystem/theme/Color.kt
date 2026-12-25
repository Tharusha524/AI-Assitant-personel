package com.lifepilot.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.lifepilot.domain.model.AccentColor

/** The tones of one accent colour, for light and dark themes. */
internal data class AccentPalette(
    val lightPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
)

internal fun AccentColor.palette(): AccentPalette = when (this) {
    AccentColor.PILOT_BLUE -> AccentPalette(
        lightPrimary = Color(0xFF3557D6), lightContainer = Color(0xFFDDE1FF), lightOnContainer = Color(0xFF001257),
        darkPrimary = Color(0xFFB8C3FF), darkOnPrimary = Color(0xFF002388),
        darkContainer = Color(0xFF173DBE), darkOnContainer = Color(0xFFDDE1FF),
    )
    AccentColor.TEAL -> AccentPalette(
        lightPrimary = Color(0xFF006A6A), lightContainer = Color(0xFF9CF1F0), lightOnContainer = Color(0xFF002020),
        darkPrimary = Color(0xFF80D5D4), darkOnPrimary = Color(0xFF003737),
        darkContainer = Color(0xFF004F4F), darkOnContainer = Color(0xFF9CF1F0),
    )
    AccentColor.VIOLET -> AccentPalette(
        lightPrimary = Color(0xFF6750A4), lightContainer = Color(0xFFEADDFF), lightOnContainer = Color(0xFF21005D),
        darkPrimary = Color(0xFFD0BCFF), darkOnPrimary = Color(0xFF381E72),
        darkContainer = Color(0xFF4F378B), darkOnContainer = Color(0xFFEADDFF),
    )
    AccentColor.CORAL -> AccentPalette(
        lightPrimary = Color(0xFFA43F2A), lightContainer = Color(0xFFFFDAD3), lightOnContainer = Color(0xFF3E0500),
        darkPrimary = Color(0xFFFFB4A5), darkOnPrimary = Color(0xFF631000),
        darkContainer = Color(0xFF842816), darkOnContainer = Color(0xFFFFDAD3),
    )
    AccentColor.FOREST -> AccentPalette(
        lightPrimary = Color(0xFF2E6B3F), lightContainer = Color(0xFFB1F1BC), lightOnContainer = Color(0xFF00210B),
        darkPrimary = Color(0xFF96D5A1), darkOnPrimary = Color(0xFF003918),
        darkContainer = Color(0xFF145229), darkOnContainer = Color(0xFFB1F1BC),
    )
}

/** Swatch colour shown in the accent picker. */
fun AccentColor.swatch(): Color = palette().lightPrimary

internal fun lifePilotColorScheme(accent: AccentColor, dark: Boolean): ColorScheme {
    val p = accent.palette()
    return if (dark) {
        darkColorScheme(
            primary = p.darkPrimary,
            onPrimary = p.darkOnPrimary,
            primaryContainer = p.darkContainer,
            onPrimaryContainer = p.darkOnContainer,
            secondary = Color(0xFFC3C5DD),
            onSecondary = Color(0xFF2C2F42),
            secondaryContainer = Color(0xFF434659),
            onSecondaryContainer = Color(0xFFDFE1F9),
            tertiary = Color(0xFFFFB870),
            onTertiary = Color(0xFF4A2800),
            tertiaryContainer = Color(0xFF693C00),
            onTertiaryContainer = Color(0xFFFFDCBE),
            background = Color(0xFF111318),
            onBackground = Color(0xFFE2E2E9),
            surface = Color(0xFF111318),
            onSurface = Color(0xFFE2E2E9),
            surfaceVariant = Color(0xFF44474F),
            onSurfaceVariant = Color(0xFFC4C6D0),
            surfaceContainerLowest = Color(0xFF0C0E13),
            surfaceContainerLow = Color(0xFF1A1C21),
            surfaceContainer = Color(0xFF1E2025),
            surfaceContainerHigh = Color(0xFF282A30),
            surfaceContainerHighest = Color(0xFF33353B),
            outline = Color(0xFF8E9099),
            outlineVariant = Color(0xFF44474F),
        )
    } else {
        lightColorScheme(
            primary = p.lightPrimary,
            onPrimary = Color.White,
            primaryContainer = p.lightContainer,
            onPrimaryContainer = p.lightOnContainer,
            secondary = Color(0xFF5A5D72),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFDFE1F9),
            onSecondaryContainer = Color(0xFF171B2C),
            tertiary = Color(0xFF8A5100),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFDCBE),
            onTertiaryContainer = Color(0xFF2C1600),
            background = Color(0xFFF7F8FC),
            onBackground = Color(0xFF1A1C22),
            surface = Color(0xFFF7F8FC),
            onSurface = Color(0xFF1A1C22),
            surfaceVariant = Color(0xFFE0E2EC),
            onSurfaceVariant = Color(0xFF444852),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF1F3F9),
            surfaceContainer = Color(0xFFEBEEF5),
            surfaceContainerHigh = Color(0xFFE5E8F0),
            surfaceContainerHighest = Color(0xFFDFE2EB),
            outline = Color(0xFF747883),
            outlineVariant = Color(0xFFC4C7D2),
        )
    }
}
