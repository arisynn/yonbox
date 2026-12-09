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
 * Official Yonbox brand tokens from branding/custom_svg docs/colors.json:
 * mint: #00E3B6 | offWhite: #F8FAFC | deepNavy: #0B1116 | slate: #3B4752 | lightAccent: #006B5B
 */
object YonboxColors {
    val Mint = Color(0xFF00E3B6)
    val LightAccent = Color(0xFF006B5B)
    val DeepNavy = Color(0xFF0B1116)
    val OffWhite = Color(0xFFF8FAFC)
    val Slate = Color(0xFF3B4752)
    val Emerald = Color(0xFF00C9A0)
    val Amber = Color(0xFFF59E0B)
    val Coral = Color(0xFFEF4444)
}

private val DarkColorScheme = darkColorScheme(
    primary = YonboxColors.Mint,
    onPrimary = YonboxColors.DeepNavy,
    primaryContainer = Color(0xFF0D2B27),
    onPrimaryContainer = Color(0xFF8EFCE5),
    secondary = Color(0xFF38BDF8),
    onSecondary = YonboxColors.DeepNavy,
    secondaryContainer = Color(0xFF132633),
    onSecondaryContainer = Color(0xFFBAE6FD),
    background = YonboxColors.DeepNavy,
    onBackground = YonboxColors.OffWhite,
    surface = Color(0xFF111921),
    onSurface = YonboxColors.OffWhite,
    surfaceVariant = Color(0xFF18242E),
    onSurfaceVariant = Color(0xFF91A3B3),
    outline = Color(0xFF233240),
    outlineVariant = Color(0xFF1A2631),
    error = YonboxColors.Coral,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = YonboxColors.LightAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F7EE),
    onPrimaryContainer = Color(0xFF00473C),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF075985),
    background = YonboxColors.OffWhite,
    onBackground = YonboxColors.DeepNavy,
    surface = Color(0xFFFFFFFF),
    onSurface = YonboxColors.DeepNavy,
    surfaceVariant = Color(0xFFEDF2F6),
    onSurfaceVariant = YonboxColors.Slate,
    outline = Color(0xFFDCE4EC),
    outlineVariant = Color(0xFFE8EEF4),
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
