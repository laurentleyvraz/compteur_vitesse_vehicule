package ch.compteurauto.app.ui.theme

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
import ch.compteurauto.app.domain.ThemeMode

val PauseAmber = Color(0xFFD97706)
val ResetRed = Color(0xFFC62828)
val ActiveGreen = Color(0xFF15803D)

private val SunlightLightColors = lightColorScheme(
    primary = Color(0xFF0B3D91),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF001944),
    secondary = Color(0xFFD97706),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFEDD5),
    onSecondaryContainer = Color(0xFF451A03),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFF1F5F9),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF1E293B),
    outline = Color(0xFF64748B),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF)
)

private val NightDashboardDarkColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF002033),
    primaryContainer = Color(0xFF0C2D48),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFFF59E0B),
    onSecondary = Color(0xFF2E1700),
    secondaryContainer = Color(0xFF452400),
    onSecondaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF121821),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569),
    error = Color(0xFFEF4444),
    onError = Color(0xFF2D0000)
)

private val SpeedometerTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 112.sp,
        lineHeight = 114.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-3).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontSize = 42.sp,
        lineHeight = 46.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold
    )
)

@Composable
fun SpeedometerTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (isDark) NightDashboardDarkColors else SunlightLightColors,
        typography = SpeedometerTypography,
        content = content
    )
}
