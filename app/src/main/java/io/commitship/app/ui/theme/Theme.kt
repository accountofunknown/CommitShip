package io.commitship.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.commitship.app.data.ThemePreference

data class SemanticDiffColors(
    val addedBg: Color,
    val addedFg: Color,
    val modifiedBg: Color,
    val modifiedFg: Color,
    val deletedBg: Color,
    val deletedFg: Color,
    val modeBadgeBg: Color,
    val modeBadgeFg: Color,
    val ciPass: Color,
    val ciPassBg: Color,
    val ciFail: Color,
    val ciFailBg: Color,
    val ciRunning: Color,
    val ciRunningBg: Color,
    val ciNeutral: Color,
)

private val LightDiffColors = SemanticDiffColors(
    addedBg = Color(0xFFDAFBE1),
    addedFg = Color(0xFF1A7F37),
    modifiedBg = Color(0xFFFFF8C5),
    modifiedFg = Color(0xFF9A6700),
    deletedBg = Color(0xFFFFEBE9),
    deletedFg = Color(0xFFCF222E),
    modeBadgeBg = Color(0xFFDAE3EF),
    modeBadgeFg = Color(0xFF0041A2),
    ciPass = Color(0xFF1A7F37),
    ciPassBg = Color(0xFFDAFBE1),
    ciFail = Color(0xFFCF222E),
    ciFailBg = Color(0xFFFFEBE9),
    ciRunning = Color(0xFF9A6700),
    ciRunningBg = Color(0xFFFFF8C5),
    ciNeutral = Color(0xFF565F69),
)

private val DarkDiffColors = SemanticDiffColors(
    addedBg = Color(0xFFDAFBE1),
    addedFg = Color(0xFF1A7F37),
    modifiedBg = Color(0xFFFFF8C5),
    modifiedFg = Color(0xFF9A6700),
    deletedBg = Color(0xFFFFEBE9),
    deletedFg = Color(0xFFCF222E),
    modeBadgeBg = Color(0xFF414A54),
    modeBadgeFg = Color(0xFFB2C5FF),
    ciPass = Color(0xFF1A7F37),
    ciPassBg = Color(0xFFDAFBE1),
    ciFail = Color(0xFFCF222E),
    ciFailBg = Color(0xFFFFEBE9),
    ciRunning = Color(0xFF9A6700),
    ciRunningBg = Color(0xFFFFF8C5),
    ciNeutral = Color(0xFF8D909F),
)

val LocalDiffColors = staticCompositionLocalOf { LightDiffColors }

private val LightColors = lightColorScheme(
    primary = Color(0xFF0041A2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0B57D0),
    onPrimaryContainer = Color(0xFFCED9FF),
    secondary = Color(0xFF565F69),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE3EF),
    onSecondaryContainer = Color(0xFF141C25),
    tertiary = Color(0xFF940016),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFEBE9),
    onTertiaryContainer = Color(0xFF940016),
    background = Color(0xFFF8F9FB),
    onBackground = Color(0xFF191C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191C1E),
    surfaceVariant = Color(0xFFF2F4F6),
    onSurfaceVariant = Color(0xFF424654),
    outline = Color(0xFF737785),
    outlineVariant = Color(0xFFC3C6D6),
    inverseSurface = Color(0xFF2D3133),
    inverseOnSurface = Color(0xFFEFF1F3),
    inversePrimary = Color(0xFFB2C5FF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB2C5FF),
    onPrimary = Color(0xFF002B72),
    primaryContainer = Color(0xFF0B57D0),
    onPrimaryContainer = Color(0xFFCED9FF),
    secondary = Color(0xFFBEC7D3),
    onSecondary = Color(0xFF28313A),
    secondaryContainer = Color(0xFF414A54),
    onSecondaryContainer = Color(0xFFDAE3EF),
    tertiary = Color(0xFFFFB3AE),
    onTertiary = Color(0xFF68000C),
    tertiaryContainer = Color(0xFF93000A),
    onTertiaryContainer = Color(0xFFFFCECB),
    background = Color(0xFF101415),
    onBackground = Color(0xFFE0E3E5),
    surface = Color(0xFF191C1E),
    onSurface = Color(0xFFE0E3E5),
    surfaceVariant = Color(0xFF1D2022),
    onSurfaceVariant = Color(0xFFC3C6D6),
    outline = Color(0xFF8D909F),
    outlineVariant = Color(0xFF424654),
    inverseSurface = Color(0xFFE0E3E5),
    inverseOnSurface = Color(0xFF2D3133),
    inversePrimary = Color(0xFF0856CF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

val MonoCodeStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontFeatureSettings = "tnum",
)

val MonoPathStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    fontFeatureSettings = "tnum",
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun CommitShipTheme(
    themePreference: ThemePreference,
    content: @Composable () -> Unit,
) {
    val isDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val diffColors = if (isDark) DarkDiffColors else LightDiffColors

    CompositionLocalProvider(LocalDiffColors provides diffColors) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
