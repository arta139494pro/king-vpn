package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ThemeMode

@Immutable
data class GlassTokens(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val navBarSurface: Color,
    val accentGlow: Color,
    val secondaryGlow: Color,
    val wallpaperTint: Color,
    val showWallpaper: Boolean
)

fun glassTokensFor(mode: ThemeMode): GlassTokens = when (mode) {
    ThemeMode.ROYAL_BLUE -> GlassTokens(
        backgroundTop = RoyalNavyTop,
        backgroundBottom = RoyalNavyBottom,
        cardTop = Color(0xCC11264D),
        cardBottom = Color(0xA6081329),
        borderTop = Color(0x666EC8FF),
        borderBottom = Color(0x1A2979FF),
        navBarSurface = Color(0xDC07142C),
        accentGlow = RoyalCyan,
        secondaryGlow = RoyalElectricBlue,
        wallpaperTint = RoyalElectricBlue.copy(alpha = 0.22f),
        showWallpaper = true
    )

    ThemeMode.PURPLE_NEON -> GlassTokens(
        backgroundTop = PurpleBgTop,
        backgroundBottom = PurpleBgBottom,
        cardTop = Color(0xCC28114D),
        cardBottom = Color(0xA6120626),
        borderTop = Color(0x73D946EF),
        borderBottom = Color(0x22A855F7),
        navBarSurface = Color(0xDE160830),
        accentGlow = PurpleNeon,
        secondaryGlow = PurpleViolet,
        wallpaperTint = PurpleViolet.copy(alpha = 0.34f),
        showWallpaper = true
    )

    ThemeMode.EMERALD_GREEN -> GlassTokens(
        backgroundTop = EmeraldBgTop,
        backgroundBottom = EmeraldBgBottom,
        cardTop = Color(0xCC0A3026),
        cardBottom = Color(0xA6041712),
        borderTop = Color(0x7034D399),
        borderBottom = Color(0x2010B981),
        navBarSurface = Color(0xDE051D17),
        accentGlow = EmeraldGlow,
        secondaryGlow = EmeraldPrimary,
        wallpaperTint = EmeraldPrimary.copy(alpha = 0.34f),
        showWallpaper = true
    )

    ThemeMode.CRIMSON_RED -> GlassTokens(
        backgroundTop = CrimsonBgTop,
        backgroundBottom = CrimsonBgBottom,
        cardTop = Color(0xCC380D18),
        cardBottom = Color(0xA61A050A),
        borderTop = Color(0x73FF5A79),
        borderBottom = Color(0x22EF4444),
        navBarSurface = Color(0xDE1E070D),
        accentGlow = CrimsonGlow,
        secondaryGlow = CrimsonPrimary,
        wallpaperTint = CrimsonPrimary.copy(alpha = 0.34f),
        showWallpaper = true
    )

    ThemeMode.GOLDEN_KING -> GlassTokens(
        backgroundTop = GoldBgTop,
        backgroundBottom = GoldBgBottom,
        cardTop = Color(0xCC2B210B),
        cardBottom = Color(0xA6120D04),
        borderTop = Color(0x80FBBF24),
        borderBottom = Color(0x26D97706),
        navBarSurface = Color(0xE0140F05),
        accentGlow = GoldGlow,
        secondaryGlow = GoldPrimary,
        wallpaperTint = GoldPrimary.copy(alpha = 0.28f),
        showWallpaper = true
    )

    ThemeMode.ICE_CYAN -> GlassTokens(
        backgroundTop = IceCyanBgTop,
        backgroundBottom = IceCyanBgBottom,
        cardTop = Color(0xCC08324F),
        cardBottom = Color(0xA6031829),
        borderTop = Color(0x804FF6FF),
        borderBottom = Color(0x2200B0FF),
        navBarSurface = Color(0xDE041D31),
        accentGlow = IceCyanGlow,
        secondaryGlow = IceCyanPrimary,
        wallpaperTint = IceCyanGlow.copy(alpha = 0.24f),
        showWallpaper = true
    )

    ThemeMode.ROSE_PINK -> GlassTokens(
        backgroundTop = RoseBgTop,
        backgroundBottom = RoseBgBottom,
        cardTop = Color(0xCC33142B),
        cardBottom = Color(0xA6180814),
        borderTop = Color(0x73FF5CA8),
        borderBottom = Color(0x22EC4899),
        navBarSurface = Color(0xDE1D0B18),
        accentGlow = RoseGlow,
        secondaryGlow = RosePrimary,
        wallpaperTint = RosePrimary.copy(alpha = 0.30f),
        showWallpaper = true
    )

    ThemeMode.PURE_DARK -> GlassTokens(
        backgroundTop = PureDarkBgTop,
        backgroundBottom = PureDarkBgBottom,
        cardTop = Color(0xE01A1A1E),
        cardBottom = Color(0xCC0E0E11),
        borderTop = Color(0x47E5E7EB),
        borderBottom = Color(0x149CA3AF),
        navBarSurface = Color(0xF00B0B0D),
        accentGlow = PureDarkGlow,
        secondaryGlow = PureDarkPrimary,
        wallpaperTint = Color.Transparent,
        showWallpaper = false
    )
}

fun colorSchemeFor(mode: ThemeMode): ColorScheme {
    val tokens = glassTokensFor(mode)
    return darkColorScheme(
        primary = tokens.secondaryGlow,
        onPrimary = if (mode == ThemeMode.GOLDEN_KING || mode == ThemeMode.PURE_DARK) Color(0xFF0A0A0C) else IceWhite,
        primaryContainer = tokens.cardTop.copy(alpha = 1f),
        onPrimaryContainer = tokens.accentGlow,
        secondary = tokens.accentGlow,
        onSecondary = tokens.backgroundTop,
        secondaryContainer = tokens.cardBottom.copy(alpha = 1f),
        onSecondaryContainer = tokens.accentGlow,
        tertiary = ConnectedEmerald,
        onTertiary = tokens.backgroundTop,
        background = tokens.backgroundTop,
        onBackground = IceWhite,
        surface = tokens.cardTop.copy(alpha = 0.96f),
        onSurface = IceWhite,
        surfaceVariant = tokens.cardBottom.copy(alpha = 0.95f),
        onSurfaceVariant = FrostSlate,
        outline = tokens.borderTop.copy(alpha = 0.55f),
        outlineVariant = tokens.borderBottom.copy(alpha = 0.65f),
        error = ErrorCrimson,
        onError = IceWhite
    )
}

val LocalGlassTokens = staticCompositionLocalOf { glassTokensFor(ThemeMode.ROYAL_BLUE) }

val KingVpnShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun KingVpnTheme(
    themeMode: ThemeMode = ThemeMode.ROYAL_BLUE,
    language: AppLanguage = AppLanguage.PERSIAN,
    content: @Composable () -> Unit
) {
    val targetTokens = glassTokensFor(themeMode)
    val animSpec = tween<Color>(durationMillis = 360)

    val bgTop by animateColorAsState(targetTokens.backgroundTop, animSpec, label = "bg_top")
    val bgBottom by animateColorAsState(targetTokens.backgroundBottom, animSpec, label = "bg_bottom")
    val cardTop by animateColorAsState(targetTokens.cardTop, animSpec, label = "card_top")
    val cardBottom by animateColorAsState(targetTokens.cardBottom, animSpec, label = "card_bottom")
    val borderTop by animateColorAsState(targetTokens.borderTop, animSpec, label = "border_top")
    val borderBottom by animateColorAsState(targetTokens.borderBottom, animSpec, label = "border_bottom")
    val navSurface by animateColorAsState(targetTokens.navBarSurface, animSpec, label = "nav_surface")
    val accentGlow by animateColorAsState(targetTokens.accentGlow, animSpec, label = "accent_glow")
    val secondaryGlow by animateColorAsState(targetTokens.secondaryGlow, animSpec, label = "secondary_glow")
    val wallpaperTint by animateColorAsState(targetTokens.wallpaperTint, animSpec, label = "wall_tint")

    val animatedTokens = GlassTokens(
        backgroundTop = bgTop,
        backgroundBottom = bgBottom,
        cardTop = cardTop,
        cardBottom = cardBottom,
        borderTop = borderTop,
        borderBottom = borderBottom,
        navBarSurface = navSurface,
        accentGlow = accentGlow,
        secondaryGlow = secondaryGlow,
        wallpaperTint = wallpaperTint,
        showWallpaper = targetTokens.showWallpaper
    )

    val baseScheme = colorSchemeFor(themeMode)
    val animatedScheme = baseScheme.copy(
        primary = secondaryGlow,
        secondary = accentGlow,
        background = bgTop,
        surface = cardTop.copy(alpha = 0.96f),
        surfaceVariant = cardBottom.copy(alpha = 0.95f),
        outline = borderTop.copy(alpha = 0.55f)
    )

    val layoutDirection = if (language == AppLanguage.PERSIAN) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    CompositionLocalProvider(
        LocalGlassTokens provides animatedTokens,
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = KingVpnTypography,
            shapes = KingVpnShapes,
            content = content
        )
    }
}
