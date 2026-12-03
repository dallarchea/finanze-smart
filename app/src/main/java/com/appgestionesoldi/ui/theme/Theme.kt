package com.appgestionesoldi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- Palette ----
// Verde: colore principale (azioni, entrate, valori positivi)
// Giallo: accento (card in evidenza, grafici, highlights)
private val Green600 = Color(0xFF16A34A)
private val Green700 = Color(0xFF15803D)
private val Green100 = Color(0xFFDCFCE7)
private val Green900 = Color(0xFF052E16)
private val Green400 = Color(0xFF4ADE80)
private val Green300 = Color(0xFF86EFAC)

private val Yellow400 = Color(0xFFFACC15)
private val Yellow300 = Color(0xFFFDE047)
private val Yellow100 = Color(0xFFFEF9C3)
private val Yellow900 = Color(0xFF422006)

private val Ink = Color(0xFF0A0A0A)
private val Red500 = Color(0xFFE5484D)
private val Red400 = Color(0xFFFF6B6B)

private val LightColors = lightColorScheme(
    primary = Green600,
    onPrimary = Color.White,
    primaryContainer = Green100,
    onPrimaryContainer = Green900,
    secondary = Yellow400,
    onSecondary = Ink,
    secondaryContainer = Yellow100,
    onSecondaryContainer = Yellow900,
    tertiary = Green700,
    onTertiary = Color.White,
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF4F4F0),
    onSurfaceVariant = Color(0xFF6B6B66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAF7),
    surfaceContainer = Color(0xFFF6F6F2),
    surfaceContainerHigh = Color(0xFFF1F1EC),
    surfaceContainerHighest = Color(0xFFEBEBE5),
    outline = Color(0xFFD9D9D2),
    outlineVariant = Color(0xFFEDEDE8),
    error = Red500,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Green400,
    onPrimary = Green900,
    primaryContainer = Color(0xFF14361F),
    onPrimaryContainer = Green300,
    secondary = Yellow400,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF3A3108),
    onSecondaryContainer = Yellow300,
    tertiary = Green300,
    onTertiary = Green900,
    background = Ink,
    onBackground = Color(0xFFF5F5F0),
    surface = Ink,
    onSurface = Color(0xFFF5F5F0),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFFA3A39C),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF121212),
    surfaceContainer = Color(0xFF161616),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF242424),
    outline = Color(0xFF3A3A36),
    outlineVariant = Color(0xFF262624),
    error = Red400,
    onError = Ink,
)

/** Colori semantici extra non presenti nello schema Material. */
@Immutable
data class FinanceColors(
    val income: Color,
    val expense: Color,
    val warning: Color,
    val chart: List<Color>,
)

private val LightFinance = FinanceColors(
    income = Green600,
    expense = Red500,
    warning = Color(0xFFEAB308),
    chart = listOf(
        Green600, Yellow400, Color(0xFF0A0A0A), Green300,
        Color(0xFFCA8A04), Color(0xFF65A30D), Color(0xFFA3A39C), Color(0xFF14532D)
    ),
)

private val DarkFinance = FinanceColors(
    income = Green400,
    expense = Red400,
    warning = Yellow400,
    chart = listOf(
        Green400, Yellow400, Color(0xFFF5F5F0), Green700,
        Color(0xFFCA8A04), Color(0xFFA3E635), Color(0xFF6B6B66), Yellow100
    ),
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinance }

object AppTheme {
    val finance: FinanceColors
        @Composable get() = LocalFinanceColors.current
}

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun AppGestioneSoldiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalFinanceColors provides if (dark) DarkFinance else LightFinance
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
