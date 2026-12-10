package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.engine.AppThemeMode
import com.example.engine.ShiftCode

@Immutable
data class ShiftColorStyle(
    val container: Color,
    val content: Color,
    val accent: Color,
    val hasDoubleBorder: Boolean = false,
)

@Immutable
data class ShiftPalette(
    val isDark: Boolean,
    val morning: ShiftColorStyle,
    val afternoon: ShiftColorStyle,
    val night: ShiftColorStyle,
    val day12: ShiftColorStyle,
    val night12: ShiftColorStyle,
    val perm: ShiftColorStyle,
    val rip: ShiftColorStyle,
    val ferie: ShiftColorStyle,
    val mal: ShiftColorStyle,
    val extra: ShiftColorStyle,
    val alertRed: Color,
    val alertRedContainer: Color,
    val alertOnRedContainer: Color,
    val okGreen: Color,
    val okGreenContainer: Color,
    val gold: Color,
    val goldBright: Color,
    val nightDeep: Color,
    val nightPanel: Color,
    val cardBorderGold: Color,
    val secondaryBtnBg: Color,
    val secondaryBtnBorder: Color,
    val secondaryBtnContent: Color,
) {
    fun styleFor(code: ShiftCode): ShiftColorStyle = when (code) {
        ShiftCode.M -> morning
        ShiftCode.P -> afternoon
        ShiftCode.N -> night
        ShiftCode.D12 -> day12
        ShiftCode.N12 -> night12
        ShiftCode.PERM -> perm
        ShiftCode.RIP -> rip
        ShiftCode.FERIE -> ferie
        ShiftCode.MAL -> mal
        ShiftCode.EXTRA -> extra
    }
}

private val LightShiftPalette = ShiftPalette(
    isDark = false,
    morning = ShiftColorStyle(
        container = Color(0xFFFACC15),
        content = Color(0xFF0F172A),
        accent = Color(0xFFCA8A04),
    ),
    afternoon = ShiftColorStyle(
        container = Color(0xFFF97316),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFC2410C),
    ),
    night = ShiftColorStyle(
        container = Color(0xFF1E3A8A),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFF0F172A),
    ),
    day12 = ShiftColorStyle(
        container = Color(0xFFFACC15),
        content = Color(0xFF0F172A),
        accent = Color(0xFFB45309),
        hasDoubleBorder = true,
    ),
    night12 = ShiftColorStyle(
        container = Color(0xFF172554),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFD4AF37),
        hasDoubleBorder = true,
    ),
    perm = ShiftColorStyle(
        container = Color(0xFF10B981),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFF047857),
    ),
    rip = ShiftColorStyle(
        container = Color(0xFFE2E8F0),
        content = Color(0xFF334155),
        accent = Color(0xFF64748B),
    ),
    ferie = ShiftColorStyle(
        container = Color(0xFFA855F7),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFF7E22CE),
    ),
    mal = ShiftColorStyle(
        container = Color(0xFFEF4444),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFB91C1C),
    ),
    extra = ShiftColorStyle(
        container = Color(0xFF06B6D4),
        content = Color(0xFF0F172A),
        accent = Color(0xFF0E7490),
    ),
    alertRed = AlertRedLight,
    alertRedContainer = AlertRedContainerLight,
    alertOnRedContainer = AlertOnRedContainerLight,
    okGreen = OkGreenLight,
    okGreenContainer = OkGreenContainerLight,
    gold = OlimpicoGoldDark,
    goldBright = OlimpicoGoldBright,
    nightDeep = OlimpicoNightDeep,
    nightPanel = Color(0xFFF1F5F9),
    cardBorderGold = Color(0x809A7B1C),
    secondaryBtnBg = OlimpicoNightNavy,
    secondaryBtnBorder = OlimpicoGold,
    secondaryBtnContent = Color.White,
)

private val DarkShiftPalette = ShiftPalette(
    isDark = true,
    morning = ShiftColorStyle(
        container = Color(0xFFFACC15),
        content = Color(0xFF0F172A),
        accent = Color(0xFFFDE047),
    ),
    afternoon = ShiftColorStyle(
        container = Color(0xFFF97316),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFFB923C),
    ),
    night = ShiftColorStyle(
        container = Color(0xFF1E3A8A),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFF60A5FA),
    ),
    day12 = ShiftColorStyle(
        container = Color(0xFFFACC15),
        content = Color(0xFF0F172A),
        accent = Color(0xFFB45309),
        hasDoubleBorder = true,
    ),
    night12 = ShiftColorStyle(
        container = Color(0xFF172554),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFD4AF37),
        hasDoubleBorder = true,
    ),
    perm = ShiftColorStyle(
        container = Color(0xFF10B981),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFF34D399),
    ),
    rip = ShiftColorStyle(
        container = Color(0xFFE2E8F0),
        content = Color(0xFF334155),
        accent = Color(0xFF94A3B8),
    ),
    ferie = ShiftColorStyle(
        container = Color(0xFFA855F7),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFC084FC),
    ),
    mal = ShiftColorStyle(
        container = Color(0xFFEF4444),
        content = Color(0xFFFFFFFF),
        accent = Color(0xFFF87171),
    ),
    extra = ShiftColorStyle(
        container = Color(0xFF06B6D4),
        content = Color(0xFF0F172A),
        accent = Color(0xFF22D3EE),
    ),
    alertRed = AlertRedDark,
    alertRedContainer = AlertRedContainerDark,
    alertOnRedContainer = AlertOnRedContainerDark,
    okGreen = OkGreenDark,
    okGreenContainer = OkGreenContainerDark,
    gold = OlimpicoGold,
    goldBright = OlimpicoGoldBright,
    nightDeep = OlimpicoNightDeep,
    nightPanel = OlimpicoSecondaryPanel,
    cardBorderGold = Color(0x73D4AF37),
    secondaryBtnBg = OlimpicoSecondaryPanel,
    secondaryBtnBorder = Color(0x99D4AF37),
    secondaryBtnContent = Color.White,
)

val LocalShiftPalette = staticCompositionLocalOf { DarkShiftPalette }

private val DarkColorScheme = darkColorScheme(
    primary = OpsCyanDark,
    onPrimary = OpsOnCyanDark,
    primaryContainer = OpsCyanContainerDark,
    onPrimaryContainer = OpsOnCyanContainerDark,
    secondary = OpsSlateDark,
    secondaryContainer = OpsSlateContainerDark,
    onSecondaryContainer = Color(0xFFE0F2FE),
    background = OpsBgDark,
    onBackground = OpsOnBgDark,
    surface = OpsSurfaceDark,
    onSurface = OpsOnBgDark,
    surfaceVariant = OpsSurfaceVariantDark,
    onSurfaceVariant = OpsOnSurfaceVariantDark,
    surfaceContainerLow = Color(0xE60B132B),
    surfaceContainer = Color(0xF00B132B),
    surfaceContainerHigh = Color(0xF5111C38),
    outline = OpsOutlineDark,
    outlineVariant = Color(0xFF253559),
    error = AlertRedDark,
    errorContainer = AlertRedContainerDark,
    onErrorContainer = AlertOnRedContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = OpsCyanLight,
    onPrimary = OpsOnCyanLight,
    primaryContainer = OpsCyanContainerLight,
    onPrimaryContainer = OpsOnCyanContainerLight,
    secondary = OpsSlateLight,
    secondaryContainer = OpsSlateContainerLight,
    background = OpsBgLight,
    onBackground = OpsOnBgLight,
    surface = OpsSurfaceLight,
    onSurface = OpsOnBgLight,
    surfaceVariant = OpsSurfaceVariantLight,
    onSurfaceVariant = OpsOnSurfaceVariantLight,
    outline = OpsOutlineLight,
    error = AlertRedLight,
    errorContainer = AlertRedContainerLight,
    onErrorContainer = AlertOnRedContainerLight,
)

@Composable
fun TurniH24Theme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val shiftPalette = if (useDark) DarkShiftPalette else LightShiftPalette

    CompositionLocalProvider(LocalShiftPalette provides shiftPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
