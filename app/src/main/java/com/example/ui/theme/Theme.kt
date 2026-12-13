package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = MintEmeraldDark,
    onPrimary = OnMintEmeraldDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFFAEF4CF),
    secondary = WarmGoldDark,
    onSecondary = OnWarmGoldDark,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = Color(0xFFFFDFA6),
    tertiary = Color(0xFF7FD5DF),
    onTertiary = Color(0xFF00363C),
    tertiaryContainer = Color(0xFF174E54),
    onTertiaryContainer = Color(0xFFCBEBF0),
    background = ObsidianBackground,
    onBackground = InkOnDark,
    surface = ObsidianSurface,
    onSurface = InkOnDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkMutedOnDark,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = Color(0xFF22312B),
    surfaceContainerHighest = Color(0xFF2A3B34),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF22332C),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val LightColorScheme = lightColorScheme(
    primary = ForestEmerald,
    onPrimary = Color.White,
    primaryContainer = ForestEmeraldContainer,
    onPrimaryContainer = OnForestEmeraldContainer,
    secondary = EditorialAmber,
    onSecondary = Color.White,
    secondaryContainer = EditorialAmberContainer,
    onSecondaryContainer = OnEditorialAmberContainer,
    tertiary = SlateTeal,
    onTertiary = Color.White,
    tertiaryContainer = SlateTealContainer,
    onTertiaryContainer = OnSlateTealContainer,
    background = WarmAlabaster,
    onBackground = CharcoalInk,
    surface = WarmPaper,
    onSurface = CharcoalInk,
    surfaceVariant = WarmPaperVariant,
    onSurfaceVariant = CharcoalMuted,
    surfaceContainerLowest = WarmPaper,
    surfaceContainerLow = Color(0xFFF6F3EC),
    surfaceContainer = WarmPaperVariant,
    surfaceContainerHigh = Color(0xFFE9E4D8),
    surfaceContainerHighest = Color(0xFFE0DACB),
    outline = WarmOutline,
    outlineVariant = WarmOutlineSubtle,
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = OnCrimsonErrorContainer
)

val BriefCastShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BriefCastTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = BriefCastShapes,
        content = content
    )
}
