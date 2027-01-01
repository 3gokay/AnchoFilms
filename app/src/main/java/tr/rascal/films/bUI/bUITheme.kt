package tr.rascal.films.bUI

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tr.rascal.films.R

val bUIBrandFont: FontFamily = FontFamily(Font(R.font.ngetic_modern))

@Immutable
data class bUIPalette(
    val Background: Color,
    val Surface1: Color,
    val Surface2: Color,
    val Surface3: Color,
    val TextPrimary: Color,
    val TextSecondary: Color,
    val TextMuted: Color,
    val TextDim: Color,
    val Accent: Color,
    val AccentInk: Color,
    val AccentSoft: Color,
    val AccentText: Color,
    val Gold: Color,
    val GoldSoft: Color,
    val Ok: Color,
    val OkSoft: Color,
    val OkText: Color,
    val Warn: Color,
    val WarnSoft: Color,
    val WarnText: Color,
    val Danger: Color,
    val DangerSoft: Color,
    val DangerText: Color,
    val Overlay: Color,
    val IsDark: Boolean,
)

// AnchoFilms OLED dark palette (flat surfaces, zero hard borders, zero gradients)
val bUIDarkColors = bUIPalette(
    Background = Color(0xFF050505),
    Surface1 = Color(0xFF0D0D0D),
    Surface2 = Color(0xFF141414),
    Surface3 = Color(0xFF1E1E22),
    TextPrimary = Color(0xFFFFFFFF),
    TextSecondary = Color(0xFFEEEEEE),
    TextMuted = Color(0xFFB5B5B5),
    TextDim = Color(0xFF757575),
    Accent = Color(0xFFE53935),
    AccentInk = Color(0xFFFFFFFF),
    AccentSoft = Color(0xFF2A1212),
    AccentText = Color(0xFFFF6B6B),
    Gold = Color(0xFFFBBF24),
    GoldSoft = Color(0xFF292008),
    Ok = Color(0xFF4ADE80),
    OkSoft = Color(0xFF0D2618),
    OkText = Color(0xFF4ADE80),
    Warn = Color(0xFFFBBF24),
    WarnSoft = Color(0xFF2A2008),
    WarnText = Color(0xFFFBBF24),
    Danger = Color(0xFFF87171),
    DangerSoft = Color(0xFF2A1212),
    DangerText = Color(0xFFF87171),
    Overlay = Color(0xC2000000),
    IsDark = true,
)

// AnchoFilms clean light palette (flat surfaces, zero hard borders, zero gradients)
val bUILightColors = bUIPalette(
    Background = Color(0xFFF5F5F7),
    Surface1 = Color(0xFFFFFFFF),
    Surface2 = Color(0xFFECECEF),
    Surface3 = Color(0xFFE0E0E5),
    TextPrimary = Color(0xFF111114),
    TextSecondary = Color(0xFF2C2C32),
    TextMuted = Color(0xFF666670),
    TextDim = Color(0xFF8E8E98),
    Accent = Color(0xFFD32F2F),
    AccentInk = Color(0xFFFFFFFF),
    AccentSoft = Color(0xFFFDEAEA),
    AccentText = Color(0xFFB71C1C),
    Gold = Color(0xFFB45309),
    GoldSoft = Color(0xFFFEF3C7),
    Ok = Color(0xFF15803D),
    OkSoft = Color(0xFFDCFCE7),
    OkText = Color(0xFF15803D),
    Warn = Color(0xFFB45309),
    WarnSoft = Color(0xFFFEF3C7),
    WarnText = Color(0xFFB45309),
    Danger = Color(0xFFB91C1C),
    DangerSoft = Color(0xFFFEE2E2),
    DangerText = Color(0xFFB91C1C),
    Overlay = Color(0x66111114),
    IsDark = false,
)

object bUIRadius {
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Pill = 999.dp
}

@Immutable
data class bUITypography(
    val DisplayLg: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.9).sp,
    ),
    val DisplayMd: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
    ),
    val Title: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.2).sp,
    ),
    val Body: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    val Label: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    val Caption: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

val LocalbUIColors = staticCompositionLocalOf { bUIDarkColors }
val LocalbUIType = staticCompositionLocalOf { bUITypography() }

object bUITheme {
    val Colors: bUIPalette
        @Composable get() = LocalbUIColors.current
    val Type: bUITypography
        @Composable get() = LocalbUIType.current
}

@Composable
fun bUITheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = if (dark) bUIDarkColors else bUILightColors
    val type = remember { bUITypography() }
    val materialScheme = remember(dark) {
        if (dark) {
            darkColorScheme(
                primary = bUIDarkColors.Accent,
                onPrimary = bUIDarkColors.AccentInk,
                background = bUIDarkColors.Background,
                onBackground = bUIDarkColors.TextPrimary,
                surface = bUIDarkColors.Surface1,
                onSurface = bUIDarkColors.TextPrimary,
                surfaceVariant = bUIDarkColors.Surface2,
                onSurfaceVariant = bUIDarkColors.TextMuted,
                error = bUIDarkColors.Danger,
                onError = bUIDarkColors.AccentInk,
            )
        } else {
            lightColorScheme(
                primary = bUILightColors.Accent,
                onPrimary = bUILightColors.AccentInk,
                background = bUILightColors.Background,
                onBackground = bUILightColors.TextPrimary,
                surface = bUILightColors.Surface1,
                onSurface = bUILightColors.TextPrimary,
                surfaceVariant = bUILightColors.Surface2,
                onSurfaceVariant = bUILightColors.TextMuted,
                error = bUILightColors.Danger,
                onError = bUILightColors.AccentInk,
            )
        }
    }

    MaterialTheme(colorScheme = materialScheme) {
        CompositionLocalProvider(
            LocalbUIColors provides palette,
            LocalbUIType provides type,
            LocalContentColor provides palette.TextPrimary,
            content = content,
        )
    }
}
