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

val CachyTeal = Color(0xFF00AA88)
val CachyCyan = Color(0xFF00CCFF)
val CachyMint = Color(0xFF00FFCC)
val CachyInk = Color(0xFF001419)

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

private val CachyDarkColors = darkColorScheme(
    primary = Color(0xFF00CCFF),
    onPrimary = Color(0xFF001820),
    primaryContainer = Color(0xFF0B4657),
    onPrimaryContainer = Color(0xFFCCF5FF),
    inversePrimary = Color(0xFF66E0FF),
    secondary = Color(0xFF00AA88),
    onSecondary = Color(0xFF00120D),
    secondaryContainer = Color(0xFF06483A),
    onSecondaryContainer = Color(0xFF99FFEF),
    tertiary = Color(0xFF00FFCC),
    onTertiary = Color(0xFF00201A),
    tertiaryContainer = Color(0xFF00594A),
    onTertiaryContainer = Color(0xFF99FFEF),
    background = Color(0xFF050E10),
    onBackground = Color(0xFFE6F3F5),
    surface = Color(0xFF071416),
    onSurface = Color(0xFFE6F3F5),
    surfaceVariant = Color(0xFF123034),
    onSurfaceVariant = Color(0xFF9DB6BA),
    surfaceTint = Color(0xFF00CCFF),
    inverseSurface = Color(0xFF0F3036),
    inverseOnSurface = Color(0xFFE6F3F5),
    error = Color(0xFFFF6B7A),
    onError = Color(0xFF3A0010),
    errorContainer = Color(0xFF6B1522),
    onErrorContainer = Color(0xFFFFDAD9),
    outline = Color(0xFF5B8388),
    outlineVariant = Color(0xFF1C3B40),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF1F4247),
    surfaceDim = Color(0xFF050E10),
    surfaceContainerLowest = Color(0xFF0A191C),
    surfaceContainerLow = Color(0xFF0D2023),
    surfaceContainer = Color(0xFF10262A),
    surfaceContainerHigh = Color(0xFF142E32),
    surfaceContainerHighest = Color(0xFF19363A)
)

private val AppTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = Inter),
        displayMedium = base.displayMedium.copy(fontFamily = Inter),
        displaySmall = base.displaySmall.copy(fontFamily = Inter),
        headlineLarge = base.headlineLarge.copy(fontFamily = Inter),
        headlineMedium = base.headlineMedium.copy(fontFamily = Inter, letterSpacing = (-0.4).sp),
        headlineSmall = base.headlineSmall.copy(fontFamily = Inter),
        titleLarge = base.titleLarge.copy(fontFamily = Inter, letterSpacing = (-0.2).sp),
        titleMedium = base.titleMedium.copy(fontFamily = Inter),
        titleSmall = base.titleSmall.copy(fontFamily = Inter),
        bodyLarge = base.bodyLarge.copy(fontFamily = Inter),
        bodyMedium = base.bodyMedium.copy(fontFamily = Inter),
        bodySmall = base.bodySmall.copy(fontFamily = Inter),
        labelLarge = base.labelLarge.copy(fontFamily = Inter),
        labelMedium = base.labelMedium.copy(fontFamily = Inter),
        labelSmall = base.labelSmall.copy(fontFamily = Inter)
    )
}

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
        colorScheme = CachyDarkColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
