package app.airlink.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * AirLink visual language: deep space navy, frosted cards and an aurora
 * cyan -> indigo accent.
 */
object Air {
    val BackgroundTop = Color(0xFF0A1120)
    val Background = Color(0xFF060A12)
    val Surface = Color(0xFF0F1626)
    val SurfaceHigh = Color(0xFF141E32)
    val Border = Color(0xFF22304A)
    val BorderSoft = Color(0xFF1A2740)

    val TextPrimary = Color(0xFFF2F6FF)
    val TextSecondary = Color(0xFF95A4BF)
    val TextMuted = Color(0xFF64748B)

    val Cyan = Color(0xFF5EEAD4)
    val Sky = Color(0xFF60A5FA)
    val Indigo = Color(0xFF818CF8)
    val Violet = Color(0xFFC4B5FD)
    val Good = Color(0xFF4ADE80)
    val Bad = Color(0xFFFB7185)
    val Amber = Color(0xFFFCD34D)

    val CardShape = RoundedCornerShape(24.dp)
    val RowShape = RoundedCornerShape(18.dp)
    val ButtonShape = RoundedCornerShape(18.dp)
    val PillShape = RoundedCornerShape(100.dp)
}

val AccentGradient = Brush.linearGradient(
    colors = listOf(Air.Cyan, Air.Sky, Air.Indigo)
)

val AccentGradientFlipped = Brush.linearGradient(
    colors = listOf(Air.Indigo, Air.Sky, Air.Cyan)
)

val BackgroundGradient = Brush.verticalGradient(
    colors = listOf(Air.BackgroundTop, Air.Background)
)

private val AirColors = darkColorScheme(
    primary = Air.Cyan,
    onPrimary = Color(0xFF04201D),
    secondary = Air.Indigo,
    onSecondary = Color(0xFF0B1020),
    tertiary = Air.Violet,
    background = Air.Background,
    onBackground = Air.TextPrimary,
    surface = Air.Surface,
    onSurface = Air.TextPrimary,
    surfaceVariant = Air.SurfaceHigh,
    onSurfaceVariant = Air.TextSecondary,
    outline = Air.Border,
    outlineVariant = Air.BorderSoft,
    error = Air.Bad,
    onError = Color.White
)

private val AirTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1.2).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 27.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.7.sp
    )
)

@Composable
fun AirLinkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AirColors,
        typography = AirTypography,
        content = content
    )
}
