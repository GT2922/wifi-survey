package com.pepperwood.sitesurvey.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, DARK, LIGHT }

class ThemeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("theme", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(readMode())
    private val _dynamic = MutableStateFlow(prefs.getBoolean(DYNAMIC, false))
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()
    val dynamicColor: StateFlow<Boolean> = _dynamic.asStateFlow()

    fun set(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.name).apply()
        _mode.value = mode
    }

    fun setDynamic(enabled: Boolean) {
        prefs.edit().putBoolean(DYNAMIC, enabled).apply()
        _dynamic.value = enabled
    }

    private fun readMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY, ThemeMode.DARK.name)!!) }
            .getOrDefault(ThemeMode.DARK)

    private companion object {
        const val KEY = "mode"
        const val DYNAMIC = "dynamic"
    }
}

val Band24 = Color(0xFFF6C453)
val OnBand24 = Color(0xFF3D2E00)
val Band5 = Color(0xFF7FDBFF)
val OnBand5 = Color(0xFF003044)
val Band6 = Color(0xFFD7B4FF)
val OnBand6 = Color(0xFF2A1050)
val YouAreHere = Color(0xFF4C8DFF)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7DFFB3),
    onPrimary = Color(0xFF003322),
    primaryContainer = Color(0xFF0E5C3A),
    onPrimaryContainer = Color(0xFFB9FFD6),
    secondary = Color(0xFFFFC857),
    onSecondary = Color(0xFF3D2E00),
    secondaryContainer = Color(0xFF5C4300),
    onSecondaryContainer = Color(0xFFFFE7A3),
    tertiary = Color(0xFF8ECAFF),
    onTertiary = Color(0xFF00344D),
    tertiaryContainer = Color(0xFF004C6E),
    onTertiaryContainer = Color(0xFFD0ECFF),
    background = Color(0xFF07110E),
    onBackground = Color(0xFFE7F2EB),
    surface = Color(0xFF0C1914),
    surfaceContainerLowest = Color(0xFF07110E),
    surfaceContainerLow = Color(0xFF10201A),
    surfaceContainer = Color(0xFF162820),
    surfaceContainerHigh = Color(0xFF1E3329),
    surfaceContainerHighest = Color(0xFF283E33),
    onSurface = Color(0xFFE7F2EB),
    onSurfaceVariant = Color(0xFFC5D5CB),
    outline = Color(0xFF3E5248),
    outlineVariant = Color(0xFF2A3B33),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6B3A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC6F6D8),
    onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF7A5B00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Color(0xFF261A00),
    tertiary = Color(0xFF005F86),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC8E8FF),
    onTertiaryContainer = Color(0xFF001E2C),
    background = Color(0xFFF3F7F4),
    onBackground = Color(0xFF14201A),
    surface = Color(0xFFF3F7F4),
    surfaceContainerLow = Color(0xFFE7F0EA),
    surfaceContainer = Color(0xFFDCE8E0),
    surfaceContainerHigh = Color(0xFFD3E2D8),
    onSurface = Color(0xFF14201A),
    onSurfaceVariant = Color(0xFF3E4A43),
    outline = Color(0xFF6E7C74),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 36.sp, lineHeight = 44.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PepperwoodTheme(
    mode: ThemeMode,
    dynamic: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val scheme = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        DarkColors
    } else {
        LightColors
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
