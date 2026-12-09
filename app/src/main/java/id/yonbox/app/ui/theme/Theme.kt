package id.yonbox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.yonbox.app.data.ThemeMode

/**
 * Official Yonbox Branding Kit v2 tokens (`08_Guidelines/colors.json`):
 * brandNavy: #080F32 | brandBlue: #0554F7 | neutralWhite: #FFFFFF
 */
object YonboxColors {
    val BrandNavy = Color(0xFF080F32)
    val BrandBlue = Color(0xFF0554F7)
    val BrandBlueBright = Color(0xFF3E84FF) // Accessible electric blue highlight on dark navy cards
    val NeutralWhite = Color(0xFFFFFFFF)
    val LightCanvas = Color(0xFFF7F9FF)
    val Slate = Color(0xFF4F5D82)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Coral = Color(0xFFEF4444)
}

private val DarkColorScheme = darkColorScheme(
    primary = YonboxColors.BrandBlueBright,
    onPrimary = YonboxColors.NeutralWhite,
    primaryContainer = Color(0xFF0D2363),
    onPrimaryContainer = Color(0xFFD6E5FF),
    secondary = YonboxColors.BrandBlue,
    onSecondary = YonboxColors.NeutralWhite,
    secondaryContainer = Color(0xFF102054),
    onSecondaryContainer = Color(0xFFBFD7FF),
    background = YonboxColors.BrandNavy,
    onBackground = YonboxColors.NeutralWhite,
    surface = Color(0xFF0E1742),
    onSurface = YonboxColors.NeutralWhite,
    surfaceVariant = Color(0xFF162259),
    onSurfaceVariant = Color(0xFF98A7D1),
    outline = Color(0xFF233375),
    outlineVariant = Color(0xFF19265E),
    error = YonboxColors.Coral,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = YonboxColors.BrandBlue,
    onPrimary = YonboxColors.NeutralWhite,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = YonboxColors.BrandNavy,
    secondary = Color(0xFF2563EB),
    onSecondary = YonboxColors.NeutralWhite,
    secondaryContainer = Color(0xFFE7F0FF),
    onSecondaryContainer = Color(0xFF0A2463),
    background = YonboxColors.LightCanvas,
    onBackground = YonboxColors.BrandNavy,
    surface = YonboxColors.NeutralWhite,
    onSurface = YonboxColors.BrandNavy,
    surfaceVariant = Color(0xFFECF1FC),
    onSurfaceVariant = YonboxColors.Slate,
    outline = Color(0xFFD5E0F5),
    outlineVariant = Color(0xFFE5ECFA),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val MinimalTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.2.sp)
)

@Composable
fun YonboxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = scheme,
        typography = MinimalTypography,
        content = content
    )
}
