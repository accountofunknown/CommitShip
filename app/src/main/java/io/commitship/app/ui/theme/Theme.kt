package io.commitship.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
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
    val ciFail: Color,
    val ciRunning: Color,
    val ciNeutral: Color,
)

private val LightDiffColors = SemanticDiffColors(
    addedBg = Color(0xFFDCFCE7),
    addedFg = Color(0xFF166534),
    modifiedBg = Color(0xFFFEF3C7),
    modifiedFg = Color(0xFF92400E),
    deletedBg = Color(0xFFFEE2E2),
    deletedFg = Color(0xFF991B1B),
    modeBadgeBg = Color(0xFFE0E7FF),
    modeBadgeFg = Color(0xFF3730A3),
    ciPass = Color(0xFF16A34A),
    ciFail = Color(0xFFDC2626),
    ciRunning = Color(0xFFD97706),
    ciNeutral = Color(0xFF64748B),
)

private val DarkDiffColors = SemanticDiffColors(
    addedBg = Color(0xFF064E3B),
    addedFg = Color(0xFF6EE7B7),
    modifiedBg = Color(0xFF451A03),
    modifiedFg = Color(0xFFFCD34D),
    deletedBg = Color(0xFF450A0A),
    deletedFg = Color(0xFFFCA5A5),
    modeBadgeBg = Color(0xFF1E1B4B),
    modeBadgeFg = Color(0xFFA5B4FC),
    ciPass = Color(0xFF34D399),
    ciFail = Color(0xFFF87171),
    ciRunning = Color(0xFFFBBF24),
    ciNeutral = Color(0xFF94A3B8),
)

val LocalDiffColors = staticCompositionLocalOf { LightDiffColors }

private val LightColors = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF334155),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF082F49),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
)

val MonoCodeStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.sp,
    lineHeight = 18.sp,
)

val MonoPathStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
)

private val AppTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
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
            content = content,
        )
    }
}
