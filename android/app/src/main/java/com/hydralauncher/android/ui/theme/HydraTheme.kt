package com.hydralauncher.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class HydraThemePreset(
    val id: String,
    val nameEn: String,
    val nameEs: String,
    val accent: Color,
    val accentBright: Color,
    val accentDark: Color,
    val background: Color,
    val darkBackground: Color,
    val surface: Color,
    val surfaceElevated: Color,
)

val HydraThemePresets: List<HydraThemePreset> = listOf(
    HydraThemePreset(
        id = "hydra",
        nameEn = "Hydra Teal (Default)",
        nameEs = "Hydra Teal (Predeterminado)",
        accent = Color(0xFF16B195),
        accentBright = Color(0xFF22D3B4),
        accentDark = Color(0xFF0F7F6B),
        background = Color(0xFF121212),
        darkBackground = Color(0xFF0D0D0D),
        surface = Color(0xFF18181B),
        surfaceElevated = Color(0xFF202026),
    ),
    HydraThemePreset(
        id = "oled",
        nameEn = "OLED Pure Black",
        nameEs = "OLED Negro Puro",
        accent = Color(0xFF16B195),
        accentBright = Color(0xFF22D3B4),
        accentDark = Color(0xFF0F7F6B),
        background = Color(0xFF000000),
        darkBackground = Color(0xFF000000),
        surface = Color(0xFF0C0C0E),
        surfaceElevated = Color(0xFF16161B),
    ),
    HydraThemePreset(
        id = "crimson",
        nameEn = "Crimson Red",
        nameEs = "Rojo Carmesí",
        accent = Color(0xFFE11D48),
        accentBright = Color(0xFFFB7185),
        accentDark = Color(0xFF9F1239),
        background = Color(0xFF121012),
        darkBackground = Color(0xFF0B090B),
        surface = Color(0xFF1A1619),
        surfaceElevated = Color(0xFF241E22),
    ),
    HydraThemePreset(
        id = "cobalt",
        nameEn = "Cobalt Blue",
        nameEs = "Azul Cobalto",
        accent = Color(0xFF3B82F6),
        accentBright = Color(0xFF60A5FA),
        accentDark = Color(0xFF1D4ED8),
        background = Color(0xFF0E1218),
        darkBackground = Color(0xFF090C11),
        surface = Color(0xFF151B24),
        surfaceElevated = Color(0xFF1E2633),
    ),
    HydraThemePreset(
        id = "violet",
        nameEn = "Cyber Violet",
        nameEs = "Violeta Cyber",
        accent = Color(0xFF8B5CF6),
        accentBright = Color(0xFFA78BFA),
        accentDark = Color(0xFF6D28D9),
        background = Color(0xFF110F17),
        darkBackground = Color(0xFF0B0910),
        surface = Color(0xFF181522),
        surfaceElevated = Color(0xFF221E30),
    ),
    HydraThemePreset(
        id = "amber",
        nameEn = "Handheld Amber",
        nameEs = "Ámbar Portátil",
        accent = Color(0xFFF59E0B),
        accentBright = Color(0xFFFBBF24),
        accentDark = Color(0xFFB45309),
        background = Color(0xFF13110E),
        darkBackground = Color(0xFF0C0A08),
        surface = Color(0xFF1B1814),
        surfaceElevated = Color(0xFF26211B),
    ),
)

/** Design tokens from Hydra PC v5 with live Compose-observable theme presets. */
object HydraColors {
    var Background by mutableStateOf(Color(0xFF121212))
        private set
    var DarkBackground by mutableStateOf(Color(0xFF0D0D0D))
        private set
    var Surface by mutableStateOf(Color(0xFF18181B))
        private set
    var SurfaceElevated by mutableStateOf(Color(0xFF202026))
        private set
    val SurfaceFocused = Color(0xFF282A30)
    val SurfaceHover = Color(0xFF27272A)
    val Border = Color(0x16FFFFFF)
    val BorderStrong = Color(0x2EFFFFFF)

    val Muted = Color(0xFFF0F1F7)
    val Body = Color(0xFFD0D1D7)
    val Subtle = Color(0xFF8E919B)
    var Teal by mutableStateOf(Color(0xFF16B195))
        private set
    var TealBright by mutableStateOf(Color(0xFF22D3B4))
        private set
    var TealDark by mutableStateOf(Color(0xFF0F7F6B))
        private set
    var TealSoft by mutableStateOf(Color(0x2B16B195))
        private set
    var TealFocused by mutableStateOf(Color(0x4516B195))
        private set
    val Warning = Color(0xFFFFC107)
    val Error = Color(0xFFE11D48)
    val Danger = Color(0xFF801D1E)
    val FocusRing = Color(0xFFF5F7FA)
    var FocusOuter by mutableStateOf(Color(0x8816B195))
        private set

    fun applyPreset(presetId: String?) {
        val p = HydraThemePresets.firstOrNull { it.id == presetId } ?: HydraThemePresets.first()
        Background = p.background
        DarkBackground = p.darkBackground
        Surface = p.surface
        SurfaceElevated = p.surfaceElevated
        Teal = p.accent
        TealBright = p.accentBright
        TealDark = p.accentDark
        TealSoft = p.accent.copy(alpha = 0.17f)
        TealFocused = p.accent.copy(alpha = 0.27f)
        FocusOuter = p.accent.copy(alpha = 0.55f)
    }
}

private val NoPad = PlatformTextStyle(includeFontPadding = false)

private val HydraTypography = Typography(
    displaySmall = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, platformStyle = NoPad),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, platformStyle = NoPad),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, platformStyle = NoPad),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, platformStyle = NoPad),
    titleMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, platformStyle = NoPad),
    titleSmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, platformStyle = NoPad),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, platformStyle = NoPad),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, platformStyle = NoPad),
    bodySmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, platformStyle = NoPad),
    labelLarge = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, platformStyle = NoPad),
    labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, platformStyle = NoPad),
    labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, platformStyle = NoPad),
)

@Composable
fun HydraTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = HydraColors.Teal,
        onPrimary = Color(0xFF071A16),
        secondary = HydraColors.SurfaceElevated,
        onSecondary = HydraColors.Muted,
        background = HydraColors.Background,
        onBackground = HydraColors.Body,
        surface = HydraColors.DarkBackground,
        onSurface = HydraColors.Muted,
        surfaceVariant = HydraColors.Surface,
        onSurfaceVariant = HydraColors.Subtle,
        surfaceContainerLowest = Color(0xFF0A0A0C),
        surfaceContainerLow = HydraColors.DarkBackground,
        surfaceContainer = HydraColors.Surface,
        surfaceContainerHigh = HydraColors.SurfaceElevated,
        surfaceContainerHighest = HydraColors.SurfaceFocused,
        outline = HydraColors.Border,
        outlineVariant = HydraColors.BorderStrong,
        error = HydraColors.Error,
        onError = Color.White,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = HydraTypography,
        content = content,
    )
}
