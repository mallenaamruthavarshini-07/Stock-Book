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

@Immutable
data class StockBookExtras(
    val isDark: Boolean,
    val peach: Color,
    val lightOrange: Color,
    val orange: Color,
    val darkOrange: Color,
    val cream: Color,
    val cardBorder: Color,
    val cardGlow: Color,
    val inStock: Color,
    val lowStock: Color,
    val outOfStock: Color,
    val info: Color,
    val heart: Color,
    val sparkle: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val shimmerSurface: Color
)

private val LightExtras = StockBookExtras(
    isDark = false,
    peach = BrandPeach,
    lightOrange = BrandLightOrange,
    orange = BrandOrange,
    darkOrange = BrandDarkOrange,
    cream = BrandCream,
    cardBorder = PeachBorder,
    cardGlow = Color(0x33F2A568),
    inStock = StatusInStock,
    lowStock = StatusLowStock,
    outOfStock = StatusOutOfStock,
    info = StatusInfo,
    heart = StatusHeart,
    sparkle = Color(0xFFE99B35),
    heroStart = BrandOrange,
    heroEnd = BrandDarkOrange,
    shimmerSurface = PeachTint
)

private val DarkExtras = StockBookExtras(
    isDark = true,
    peach = BrandPeach,
    lightOrange = BrandLightOrange,
    orange = BrandOrange,
    darkOrange = BrandDarkOrange,
    cream = WarmWhiteInk,
    cardBorder = CocoaBorder,
    cardGlow = Color(0x40E17A35),
    inStock = StatusInStockDark,
    lowStock = StatusLowStockDark,
    outOfStock = StatusOutOfStockDark,
    info = StatusInfoDark,
    heart = Color(0xFFFF96A6),
    sparkle = StatusSparkle,
    heroStart = Color(0xFF9F4718),
    heroEnd = Color(0xFF5D270C),
    shimmerSurface = CocoaElevated
)

val LocalStockBookExtras = staticCompositionLocalOf { LightExtras }

private val LightColorScheme = lightColorScheme(
    primary = BrandOrange,
    onPrimary = Color.White,
    primaryContainer = BrandPeach,
    onPrimaryContainer = Color(0xFF431C06),
    secondary = BrandLightOrange,
    onSecondary = EspressoInk,
    secondaryContainer = PeachTint,
    onSecondaryContainer = EspressoInk,
    tertiary = BrandDarkOrange,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF3E1803),
    background = CreamCanvas,
    onBackground = EspressoInk,
    surface = CreamSurface,
    onSurface = EspressoInk,
    surfaceVariant = PeachTint,
    onSurfaceVariant = EspressoMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFAF4),
    surfaceContainer = CreamSurface,
    surfaceContainerHigh = Color(0xFFFFEFE0),
    surfaceContainerHighest = BrandPeach,
    outline = PeachBorder,
    outlineVariant = Color(0xFFF3DEC9),
    error = StatusOutOfStock,
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E3),
    onErrorContainer = Color(0xFF69120D)
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandLightOrange,
    onPrimary = Color(0xFF3A1805),
    primaryContainer = Color(0xFF5B2C11),
    onPrimaryContainer = BrandPeach,
    secondary = BrandOrange,
    onSecondary = Color.White,
    secondaryContainer = CocoaElevated,
    onSecondaryContainer = WarmWhiteInk,
    tertiary = BrandPeach,
    onTertiary = Color(0xFF3C1904),
    tertiaryContainer = Color(0xFF4A2510),
    onTertiaryContainer = BrandPeach,
    background = CocoaCanvas,
    onBackground = WarmWhiteInk,
    surface = CocoaSurface,
    onSurface = WarmWhiteInk,
    surfaceVariant = CocoaElevated,
    onSurfaceVariant = WarmMutedInk,
    surfaceContainerLowest = Color(0xFF120C08),
    surfaceContainerLow = CocoaSurface,
    surfaceContainer = Color(0xFF281C15),
    surfaceContainerHigh = CocoaElevated,
    surfaceContainerHighest = Color(0xFF3D2A20),
    outline = CocoaBorder,
    outlineVariant = Color(0xFF3A271C),
    error = StatusOutOfStockDark,
    onError = Color(0xFF4B0A07),
    errorContainer = Color(0xFF5E1B16),
    onErrorContainer = Color(0xFFFFDAD6)
)

val StockBookShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

enum class AppThemeMode(val key: String) {
    LIGHT("light"), DARK("dark"), SYSTEM("system");
    companion object {
        fun fromKey(key: String?): AppThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AmbienceMode(val key: String) {
    FULL("full"), SUBTLE("subtle"), OFF("off");
    companion object {
        fun fromKey(key: String?): AmbienceMode = entries.firstOrNull { it.key == key } ?: SUBTLE
    }
}

@Composable
fun MyStockBookTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    isTelugu: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> systemDark
    }
    val scheme = if (useDark) DarkColorScheme else LightColorScheme
    val extras = if (useDark) DarkExtras else LightExtras

    CompositionLocalProvider(LocalStockBookExtras provides extras) {
        MaterialTheme(
            colorScheme = scheme,
            typography = buildStockBookTypography(isTelugu),
            shapes = StockBookShapes,
            content = content
        )
    }
}

object StockBookTheme {
    val extras: StockBookExtras
        @Composable get() = LocalStockBookExtras.current
}
