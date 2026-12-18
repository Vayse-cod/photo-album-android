package com.evil.photoalbum.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evil.photoalbum.R

// Палитра CachyOS (циан/бирюза/мятный) в «морозном стекле».
val CachyTeal = Color(0xFF00AA88)
val CachyCyan = Color(0xFF00CCFF)
val CachyMint = Color(0xFF00FFCC)
val CachyInk = Color(0xFF001419)

// Токены стекла: тонкая ледяная обводка, плавающая панель навигации, закреплённая шапка.
val GlassStroke = Color(0x3DC7EEFF)
val GlassBar = Color(0xB3081B2A)
val GlassHeader = Color(0xE607161F)
val GlassSheet = Color(0xF80A1C2A)

private val CachyFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

private val AppTypography: Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = CachyFont),
        displayMedium = base.displayMedium.copy(fontFamily = CachyFont),
        displaySmall = base.displaySmall.copy(fontFamily = CachyFont),
        headlineLarge = base.headlineLarge.copy(fontFamily = CachyFont),
        headlineMedium = base.headlineMedium.copy(fontFamily = CachyFont, letterSpacing = (-0.4).sp),
        headlineSmall = base.headlineSmall.copy(fontFamily = CachyFont),
        titleLarge = base.titleLarge.copy(fontFamily = CachyFont, letterSpacing = (-0.2).sp),
        titleMedium = base.titleMedium.copy(fontFamily = CachyFont),
        titleSmall = base.titleSmall.copy(fontFamily = CachyFont),
        bodyLarge = base.bodyLarge.copy(fontFamily = CachyFont),
        bodyMedium = base.bodyMedium.copy(fontFamily = CachyFont),
        bodySmall = base.bodySmall.copy(fontFamily = CachyFont),
        labelLarge = base.labelLarge.copy(fontFamily = CachyFont),
        labelMedium = base.labelMedium.copy(fontFamily = CachyFont),
        labelSmall = base.labelSmall.copy(fontFamily = CachyFont)
    )
}

private val FrostDarkColors = darkColorScheme(
    primary = Color(0xFF00CCFF),
    onPrimary = Color(0xFF00161F),
    primaryContainer = Color(0x5538B6D8),
    onPrimaryContainer = Color(0xFFD6F6FF),
    inversePrimary = Color(0xFF66E0FF),
    secondary = Color(0xFF00B89A),
    onSecondary = Color(0xFF002018),
    secondaryContainer = Color(0x8C0A5A4C),
    onSecondaryContainer = Color(0xFFC2FFF2),
    tertiary = Color(0xFF66FFE7),
    onTertiary = Color(0xFF00251F),
    tertiaryContainer = Color(0x800B6A5A),
    onTertiaryContainer = Color(0xFFC2FFF2),
    background = Color(0xFF04121D),
    onBackground = Color(0xFFEAF6FB),
    surface = Color(0x9907121E),
    onSurface = Color(0xFFEAF6FB),
    surfaceVariant = Color(0x8020495E),
    onSurfaceVariant = Color(0xFFA9C6D4),
    surfaceTint = Color(0xFF00CCFF),
    inverseSurface = Color(0xF0102C3C),
    inverseOnSurface = Color(0xFFEAF6FB),
    error = Color(0xFFFF7A8A),
    onError = Color(0xFF3A0010),
    errorContainer = Color(0x99B3263A),
    onErrorContainer = Color(0xFFFFE1E3),
    outline = Color(0xFF6B99AC),
    outlineVariant = Color(0xFF2D5568),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF1C3C4E),
    surfaceDim = Color(0xFF04121D),
    // Полупрозрачные «стеклянные» поверхности: сквозь них видно ледяное свечение фона.
    surfaceContainerLowest = Color(0xB3091B29),
    surfaceContainerLow = Color(0xCC0B1E2D),
    surfaceContainer = Color(0xEB0D2232),
    surfaceContainerHigh = Color(0xF00F2434),
    surfaceContainerHighest = Color(0xF5163143)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PhotoAlbumTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FrostDarkColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
