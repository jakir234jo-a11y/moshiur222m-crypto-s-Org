package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MsDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = EmeraldOnPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldOnContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = EmeraldOnSecondaryDark,
    secondaryContainer = EmeraldSecondaryContainerDark,
    onSecondaryContainer = EmeraldOnSecondaryContainerDark,
    tertiary = EmeraldTertiaryDark,
    onTertiary = EmeraldOnTertiaryDark,
    tertiaryContainer = EmeraldTertiaryContainerDark,
    onTertiaryContainer = EmeraldOnTertiaryContainerDark,
    background = OledBackground,
    onBackground = DarkOnSurface,
    surface = OledSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = OledSurfaceHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = OledSurface,
    surfaceContainer = OledSurfaceElevated,
    surfaceContainerHigh = OledSurfaceHigh,
    outline = DarkOutline,
    error = MissedCallCrimson,
    onError = Color.White
)

private val MsLightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = EmeraldOnPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = EmeraldOnSecondaryLight,
    secondaryContainer = EmeraldSecondaryContainerLight,
    onSecondaryContainer = EmeraldOnSecondaryContainerLight,
    tertiary = EmeraldTertiaryLight,
    onTertiary = EmeraldOnTertiaryLight,
    tertiaryContainer = EmeraldTertiaryContainerLight,
    onTertiaryContainer = EmeraldOnTertiaryContainerLight,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    error = MissedCallCrimson,
    onError = Color.White
)

@Immutable
data class MessengerExtendedColors(
    val sentBubble: Color,
    val receivedBubble: Color,
    val readTick: Color,
    val onlinePulse: Color,
    val accentGreen: Color,
    val chatHeaderBg: Color,
    val composerPillBg: Color,
    val dateChipBg: Color,
    val missedCall: Color,
    val starGold: Color,
    val isDark: Boolean
)

val LocalMessengerColors = staticCompositionLocalOf {
    MessengerExtendedColors(
        sentBubble = SentBubbleLight,
        receivedBubble = ReceivedBubbleLight,
        readTick = ReadTickAzure,
        onlinePulse = OnlinePulseGreen,
        accentGreen = AccentEmeraldLight,
        chatHeaderBg = ChatHeaderLight,
        composerPillBg = ComposerPillLight,
        dateChipBg = DateChipLight,
        missedCall = MissedCallCrimson,
        starGold = StarGold,
        isDark = false
    )
}

val MsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MsMessengerTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) MsDarkColorScheme else MsLightColorScheme
    val extendedColors = MessengerExtendedColors(
        sentBubble = if (darkTheme) SentBubbleDark else SentBubbleLight,
        receivedBubble = if (darkTheme) ReceivedBubbleDark else ReceivedBubbleLight,
        readTick = ReadTickAzure,
        onlinePulse = OnlinePulseGreen,
        accentGreen = if (darkTheme) AccentEmeraldDark else AccentEmeraldLight,
        chatHeaderBg = if (darkTheme) ChatHeaderDark else ChatHeaderLight,
        composerPillBg = if (darkTheme) ComposerPillDark else ComposerPillLight,
        dateChipBg = if (darkTheme) DateChipDark else DateChipLight,
        missedCall = MissedCallCrimson,
        starGold = StarGold,
        isDark = darkTheme
    )

    CompositionLocalProvider(LocalMessengerColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MsTypography,
            shapes = MsShapes,
            content = content
        )
    }
}
