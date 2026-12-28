package com.magpie.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ui.feice.mochi.ios.IosPalette
import ui.feice.mochi.ios.MochiIosTheme

@Immutable
data class StatusBadgeColors(
    val content: Color,
    val container: Color,
)

@Immutable
data class MagpieStatusPalette(
    val running: StatusBadgeColors,
    val lanActive: StatusBadgeColors,
    val warning: StatusBadgeColors,
    val error: StatusBadgeColors,
    val stopped: StatusBadgeColors,
)

@Immutable
data class ApplePalette(
    val isDark: Boolean,
    val groupedBackground: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val tertiaryFill: Color,
    val separator: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val blue: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val indigo: Color,
    val purple: Color,
    val teal: Color,
    val pink: Color,
)

private fun IosPalette.toApplePalette(isDark: Boolean): ApplePalette = ApplePalette(
    isDark = isDark,
    groupedBackground = groupedBackground,
    cardSurface = secondaryGroupedBackground,
    elevatedSurface = tertiaryGroupedBackground,
    tertiaryFill = tertiaryFill,
    separator = separator,
    label = label,
    secondaryLabel = secondaryLabel,
    tertiaryLabel = if (isDark) Color(0xFF98989F) else Color(0xFF6E6E73),
    blue = tint,
    green = green,
    orange = orange,
    red = red,
    indigo = indigo,
    purple = purple,
    teal = teal,
    pink = pink,
)

private val AppleLightPalette = IosPalette.Light.toApplePalette(isDark = false)

private val LightStatusPalette = MagpieStatusPalette(
    running = StatusBadgeColors(content = Color(0xFF1A8939), container = Color(0x1F34C759)),
    lanActive = StatusBadgeColors(content = Color(0xFF0066CC), container = Color(0x1A0088FF)),
    warning = StatusBadgeColors(content = Color(0xFFAD5C00), container = Color(0x21FF8D28)),
    error = StatusBadgeColors(content = Color(0xFFD62228), container = Color(0x1CFF383C)),
    stopped = StatusBadgeColors(content = Color(0xFF636366), container = Color(0x1F767680)),
)

private val DarkStatusPalette = MagpieStatusPalette(
    running = StatusBadgeColors(content = Color(0xFF30D158), container = Color(0x2430D158)),
    lanActive = StatusBadgeColors(content = Color(0xFF40ADFF), container = Color(0x240091FF)),
    warning = StatusBadgeColors(content = Color(0xFFFFA84D), container = Color(0x24FF9230)),
    error = StatusBadgeColors(content = Color(0xFFFF696B), container = Color(0x24FF4245)),
    stopped = StatusBadgeColors(content = Color(0xFFA1A1A6), container = Color(0x3D767680)),
)

val LocalApplePalette = staticCompositionLocalOf { AppleLightPalette }
val LocalMagpieStatusPalette = staticCompositionLocalOf { LightStatusPalette }

val MagpieTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 37.sp,
        letterSpacing = (-0.65).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.35).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.05.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
)

val MonoTabularStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontSize = 13.sp,
    lineHeight = 18.sp,
)

@Composable
fun MagpieTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    liquidGlass: Boolean = true,
    pureBlackDark: Boolean = true,
    content: @Composable () -> Unit,
) {
    val iosPalette = remember(darkTheme, pureBlackDark) {
        IosPalette.of(isDark = darkTheme, highContrast = false, pureBlackDark = pureBlackDark)
    }
    val applePalette = remember(iosPalette, darkTheme) {
        iosPalette.toApplePalette(isDark = darkTheme)
    }
    val statusPalette = if (darkTheme) DarkStatusPalette else LightStatusPalette

    val colorScheme = remember(iosPalette, darkTheme) {
        if (darkTheme) {
            darkColorScheme(
                primary = iosPalette.tint,
                onPrimary = Color.White,
                primaryContainer = iosPalette.secondaryFill,
                onPrimaryContainer = iosPalette.label,
                secondary = iosPalette.indigo,
                onSecondary = Color.White,
                secondaryContainer = iosPalette.secondaryFill,
                onSecondaryContainer = iosPalette.label,
                background = iosPalette.groupedBackground,
                onBackground = iosPalette.label,
                surface = iosPalette.secondaryGroupedBackground,
                onSurface = iosPalette.label,
                surfaceVariant = iosPalette.tertiaryGroupedBackground,
                onSurfaceVariant = iosPalette.secondaryLabel,
                outline = iosPalette.opaqueSeparator,
                outlineVariant = iosPalette.separator,
                error = iosPalette.red,
                onError = Color.White,
                errorContainer = iosPalette.secondaryFill,
                onErrorContainer = iosPalette.red,
            )
        } else {
            lightColorScheme(
                primary = iosPalette.tint,
                onPrimary = Color.White,
                primaryContainer = iosPalette.secondaryFill,
                onPrimaryContainer = iosPalette.label,
                secondary = iosPalette.indigo,
                onSecondary = Color.White,
                secondaryContainer = iosPalette.secondaryFill,
                onSecondaryContainer = iosPalette.label,
                background = iosPalette.groupedBackground,
                onBackground = iosPalette.label,
                surface = iosPalette.secondaryGroupedBackground,
                onSurface = iosPalette.label,
                surfaceVariant = iosPalette.tertiaryFill,
                onSurfaceVariant = iosPalette.secondaryLabel,
                outline = iosPalette.opaqueSeparator,
                outlineVariant = iosPalette.separator,
                error = iosPalette.red,
                onError = Color.White,
                errorContainer = iosPalette.secondaryFill,
                onErrorContainer = iosPalette.red,
            )
        }
    }

    MochiIosTheme(
        isDark = darkTheme,
        pureBlackDark = pureBlackDark,
        glass = liquidGlass,
        blur = true,
    ) {
        CompositionLocalProvider(
            LocalApplePalette provides applePalette,
            LocalMagpieStatusPalette provides statusPalette,
        ) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = MagpieTypography,
                content = content,
            )
        }
    }
}
