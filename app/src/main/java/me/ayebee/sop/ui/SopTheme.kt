package me.ayebee.sop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import me.ayebee.sop.R
import me.ayebee.sop.model.ThemeMode

/**
 * Bundled offline Medula One display font (zero network font fetching).
 * Note: Medula One is a tall, condensed typeface, so sizes and letter-spacing are
 * gently raised for comfortable legibility across buttons, settings rows, and dialogs.
 */
val MedulaOneFamily = FontFamily(
    Font(R.font.medula_one, FontWeight.Normal),
)

private fun medulaStyle(
    sizeSp: Int,
    lineHeightSp: Int,
    letterSpacingSp: Float = 0.35f,
): TextStyle = TextStyle(
    fontFamily = MedulaOneFamily,
    fontWeight = FontWeight.Normal,
    fontSize = sizeSp.sp,
    lineHeight = lineHeightSp.sp,
    letterSpacing = letterSpacingSp.sp,
)

val MedulaOneTypography = Typography(
    displayLarge = medulaStyle(42, 46, 0.6f),
    displayMedium = medulaStyle(36, 40, 0.5f),
    displaySmall = medulaStyle(30, 34, 0.5f),
    headlineLarge = medulaStyle(28, 32, 0.5f),
    headlineMedium = medulaStyle(25, 29, 0.45f),
    headlineSmall = medulaStyle(22, 26, 0.4f),
    titleLarge = medulaStyle(22, 26, 0.4f),
    titleMedium = medulaStyle(19, 23, 0.35f),
    titleSmall = medulaStyle(17, 21, 0.35f),
    bodyLarge = medulaStyle(18, 22, 0.35f),
    bodyMedium = medulaStyle(16, 20, 0.3f),
    bodySmall = medulaStyle(14, 18, 0.3f),
    labelLarge = medulaStyle(17, 20, 0.45f),
    labelMedium = medulaStyle(15, 18, 0.4f),
    labelSmall = medulaStyle(13, 16, 0.45f),
)

@Immutable
data class SopPalette(
    val isDark: Boolean,
    val cameraBg: Color,
    val twilight: Color,
    val screenBg: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val surfacePill: Color,
    val surfaceMuted: Color,
    val headerBg: Color,
    val bottomBarBg: Color,
    val dialogBg: Color,
    val borderSubtle: Color,
    val divider: Color,
    val frameBg: Color,
    val accentOrange: Color,
    val accentOrangeLight: Color,
    val sageMint: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val textOnAccent: Color,
    val dotDone: Color,
    val danger: Color,
    val dangerText: Color,
    val chipBg: Color,
    val screenGradient: Brush,
    val inputBg: Color,
)

private val DarkSopPalette = SopPalette(
    isDark = true,
    cameraBg = Color(0xFF0D0C14),
    twilight = Color(0xFF2D3252),
    screenBg = Color(0xFF1D1938),
    surfaceCard = Color(0xFF22263C),
    surfaceElevated = Color(0xFF2A2F4A),
    surfacePill = Color(0xFF2E3247),
    surfaceMuted = Color(0x22FFFFFF),
    headerBg = Color(0xEC262B47),
    bottomBarBg = Color(0xEE181A2B),
    dialogBg = Color(0xFF242840),
    borderSubtle = Color(0x2BFFFFFF),
    divider = Color(0x1EFFFFFF),
    frameBg = Color(0xFF1A1922),
    accentOrange = Color(0xFFE4572E),
    accentOrangeLight = Color(0xFFFF9A6E),
    sageMint = Color(0xFF81B69D),
    textPrimary = Color(0xFFF4F2EE),
    textMuted = Color(0xFFC0C4D4),
    textOnAccent = Color(0xFFFFFFFF),
    dotDone = Color(0xFF56B870),
    danger = Color(0xFFE04848),
    dangerText = Color(0xFFFF9C9C),
    chipBg = Color(0x26FFFFFF),
    screenGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF25203A),
            Color(0xFF18192B),
            Color(0xFF13252E),
        )
    ),
    inputBg = Color(0xFF191C2E),
)

private val LightSopPalette = SopPalette(
    isDark = false,
    cameraBg = Color(0xFF0D0C14), // Camera viewfinder always stays near-black (PRD §9)
    twilight = Color(0xFF2D3252),
    screenBg = Color(0xFFF1F2F6),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF6F7FB),
    surfacePill = Color(0xFFE4E7F0),
    surfaceMuted = Color(0x12000000),
    headerBg = Color(0xF5FFFFFF),
    bottomBarBg = Color(0xF5FFFFFF),
    dialogBg = Color(0xFFFFFFFF),
    borderSubtle = Color(0x1C1B2238),
    divider = Color(0x141B2238),
    frameBg = Color(0xFFE3E6EE),
    accentOrange = Color(0xFFD94D24),
    accentOrangeLight = Color(0xFFD94D24),
    sageMint = Color(0xFF2C7B5F),
    textPrimary = Color(0xFF1A1D2B),
    textMuted = Color(0xFF5C6478),
    textOnAccent = Color(0xFFFFFFFF),
    dotDone = Color(0xFF2E9A54),
    danger = Color(0xFFC93434),
    dangerText = Color(0xFFC93434),
    chipBg = Color(0xFFE9ECF4),
    screenGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFF2F3F7),
            Color(0xFFECEEF4),
            Color(0xFFE6EFEA),
        )
    ),
    inputBg = Color(0xFFF5F6FA),
)

val LocalSopPalette = staticCompositionLocalOf { DarkSopPalette }

object SopTheme {
    val colors: SopPalette
        @Composable get() = LocalSopPalette.current
}

private fun sopColorScheme(p: SopPalette): ColorScheme = if (p.isDark) {
    darkColorScheme(
        primary = p.accentOrange,
        onPrimary = p.textOnAccent,
        secondary = p.sageMint,
        onSecondary = Color(0xFF0E1D17),
        background = p.screenBg,
        onBackground = p.textPrimary,
        surface = p.surfaceCard,
        onSurface = p.textPrimary,
        surfaceVariant = p.surfaceElevated,
        onSurfaceVariant = p.textMuted,
        outline = p.borderSubtle,
        error = p.danger,
        onError = Color.White,
    )
} else {
    lightColorScheme(
        primary = p.accentOrange,
        onPrimary = p.textOnAccent,
        secondary = p.sageMint,
        onSecondary = Color.White,
        background = p.screenBg,
        onBackground = p.textPrimary,
        surface = p.surfaceCard,
        onSurface = p.textPrimary,
        surfaceVariant = p.surfaceElevated,
        onSurfaceVariant = p.textMuted,
        outline = p.borderSubtle,
        error = p.danger,
        onError = Color.White,
    )
}

@Composable
fun AyeBeeTheme(
    themeMode: ThemeMode,
    content: @Composable (isDark: Boolean) -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val palette = if (isDark) DarkSopPalette else LightSopPalette
    CompositionLocalProvider(LocalSopPalette provides palette) {
        MaterialTheme(
            colorScheme = sopColorScheme(palette),
            typography = MedulaOneTypography,
        ) {
            content(isDark)
        }
    }
}

@Composable
fun sopTextFieldColors(): TextFieldColors {
    val c = SopTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        disabledTextColor = c.textMuted,
        cursorColor = c.accentOrangeLight,
        focusedBorderColor = c.accentOrangeLight,
        unfocusedBorderColor = if (c.isDark) Color(0x66FFFFFF) else Color(0x441B2238),
        focusedLabelColor = c.accentOrangeLight,
        unfocusedLabelColor = c.textMuted,
        focusedPlaceholderColor = c.textMuted,
        unfocusedPlaceholderColor = c.textMuted,
        focusedContainerColor = c.inputBg,
        unfocusedContainerColor = c.inputBg,
    )
}
