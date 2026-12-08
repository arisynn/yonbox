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

object YonboxColors {
    val CyanDark = Color(0xFF38BDF8)
    val CyanLight = Color(0xFF0284C7)
    val IndigoDark = Color(0xFF6D5BFF)
    val IndigoLight = Color(0xFF4F46E5)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Coral = Color(0xFFEF4444)
}

private val DarkColorScheme = darkColorScheme(
    primary = YonboxColors.CyanDark,
    onPrimary = Color(0xFF04131D),
    primaryContainer = Color(0xFF0C2A3E),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = YonboxColors.IndigoDark,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF1E1B4B),
    onSecondaryContainer = Color(0xFFE0E7FF),
    background = Color(0xFF090D14),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111824),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF182233),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF233044),
    outlineVariant = Color(0xFF1A2434),
    error = YonboxColors.Coral,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = YonboxColors.CyanLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = YonboxColors.IndigoLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF312E81),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFE2E8F0),
    outlineVariant = Color(0xFFEBF0F5),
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
