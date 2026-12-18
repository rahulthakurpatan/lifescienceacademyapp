package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    WARM_PAPER("Botanical"),
    HERITAGE("Heritage"),
    ROYAL("Royal"),
    MAROON("Maroon"),
    HIGH_CONTRAST_DARK("Dark");

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: HIGH_CONTRAST_DARK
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
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LifeScienceAcademyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.HIGH_CONTRAST_DARK -> true
        else -> false
    }

    val palette = when(themeMode) {
        ThemeMode.HERITAGE -> indianPalette(Color(0xFF8B3A19), Color(0xFFFFF8ED), Color(0xFFF3DFC0), Color(0xFF713818))
        ThemeMode.ROYAL -> indianPalette(Color(0xFF183767), Color(0xFFF8F8F4), Color(0xFFE2E9F4), Color(0xFF183767))
        ThemeMode.MAROON -> indianPalette(Color(0xFF70233D), Color(0xFFFFF7F0), Color(0xFFF1DFE5), Color(0xFF70233D))
        else -> indianPalette(Color(0xFF164B35), Color(0xFFF4F7EF), Color(0xFFDCEAD6), Color(0xFF173F2B))
    }
    MaterialTheme(
        colorScheme = if (isDark) HighContrastDarkColorScheme else palette,
        typography = AcademyTypography,
        shapes = AcademyShapes,
        content = content
    )
}

private fun indianPalette(primary: Color, background: Color, container: Color, ink: Color) =
    WarmPaperLightColorScheme.copy(primary = primary, onPrimary = Color.White,
        primaryContainer = container, onPrimaryContainer = ink,
        secondary = primary, onSecondary = Color.White,
        secondaryContainer = container, onSecondaryContainer = ink,
        tertiary = Color(0xFF80521B), onTertiary = Color.White,
        tertiaryContainer = Color(0xFFF6E4BD), onTertiaryContainer = Color(0xFF513609),
        background = background, onBackground = ink, surface = Color(0xFFFFFDF8),
        onSurface = ink, surfaceVariant = container, onSurfaceVariant = ink,
        surfaceContainerLow = background, surfaceContainer = container,
        surfaceContainerHigh = container)
