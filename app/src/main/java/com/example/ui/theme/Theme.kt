package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    WARM_PAPER("Warm Paper"),
    HIGH_CONTRAST_DARK("High-Contrast Dark");

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

private val WarmPaperLightColorScheme = lightColorScheme(
    primary = BotanicalForestPrimary,
    onPrimary = OnBotanicalPrimary,
    primaryContainer = BotanicalContainer,
    onPrimaryContainer = OnBotanicalContainer,
    secondary = LabTealSecondary,
    onSecondary = OnLabTealSecondary,
    secondaryContainer = LabTealContainer,
    onSecondaryContainer = OnLabTealContainer,
    tertiary = ScholarTerracottaTertiary,
    onTertiary = OnScholarTerracotta,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = OnTerracottaContainer,
    background = WarmPaperBackground,
    onBackground = WarmCharcoalInk,
    surface = CreamFolioSurface,
    onSurface = WarmCharcoalInk,
    surfaceVariant = LinenContainerLow,
    onSurfaceVariant = MutedSepiaInk,
    surfaceContainerLowest = CreamFolioSurface,
    surfaceContainerLow = LinenContainerLow,
    surfaceContainer = LinenContainerLow,
    surfaceContainerHigh = LinenContainerHigh,
    outline = PaperOutline,
    outlineVariant = PaperOutlineVariant,
    error = AcademicErrorLight,
    errorContainer = AcademicErrorContainerLight
)

private val HighContrastDarkColorScheme = darkColorScheme(
    primary = ChlorophyllMintPrimary,
    onPrimary = OnChlorophyllPrimary,
    primaryContainer = ChlorophyllContainer,
    onPrimaryContainer = OnChlorophyllContainer,
    secondary = SoftCyanSecondary,
    onSecondary = OnSoftCyanSecondary,
    secondaryContainer = SoftCyanContainer,
    onSecondaryContainer = OnSoftCyanContainer,
    tertiary = WarmAmberTertiary,
    onTertiary = OnWarmAmberTertiary,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = OnWarmAmberContainer,
    background = ObsidianInkBackground,
    onBackground = WarmChalkInk,
    surface = DarkSlateSurface,
    onSurface = WarmChalkInk,
    surfaceVariant = DarkSlateContainerLow,
    onSurfaceVariant = StoneGrayInk,
    surfaceContainerLowest = ObsidianInkBackground,
    surfaceContainerLow = DarkSlateSurface,
    surfaceContainer = DarkSlateContainerLow,
    surfaceContainerHigh = DarkSlateContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = AcademicErrorDark,
    errorContainer = AcademicErrorContainerDark
)

val AcademyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LifeScienceAcademyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.WARM_PAPER -> false
        ThemeMode.HIGH_CONTRAST_DARK -> true
    }

    MaterialTheme(
        colorScheme = if (isDark) HighContrastDarkColorScheme else WarmPaperLightColorScheme,
        typography = AcademyTypography,
        shapes = AcademyShapes,
        content = content
    )
}
