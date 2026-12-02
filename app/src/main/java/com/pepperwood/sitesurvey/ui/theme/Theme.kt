package com.pepperwood.sitesurvey.ui.theme

import android.content.Context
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, DARK, LIGHT }

class ThemeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("theme", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(read())
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun set(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.name).apply()
        _mode.value = mode
    }

    private fun read(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY, ThemeMode.DARK.name)!!) }
            .getOrDefault(ThemeMode.DARK)

    private companion object {
        const val KEY = "mode"
    }
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FDCB0),
    onPrimary = Color(0xFF003822),
    primaryContainer = Color(0xFF1B5C3A),
    onPrimaryContainer = Color(0xFFB6F5D0),
    secondary = Color(0xFFE6C27A),
    onSecondary = Color(0xFF3D2E00),
    secondaryContainer = Color(0xFF574400),
    onSecondaryContainer = Color(0xFFFFE08A),
    tertiary = Color(0xFF9ECAFF),
    background = Color(0xFF0E1512),
    onBackground = Color(0xFFE3E8E3),
    surface = Color(0xFF0E1512),
    surfaceContainer = Color(0xFF1A2420),
    surfaceContainerHigh = Color(0xFF24302A),
    onSurface = Color(0xFFE3E8E3),
    onSurfaceVariant = Color(0xFFBCC8C0),
    outline = Color(0xFF3E5248),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B5C3A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC6F2D6),
    onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF6E5600),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Color(0xFF241A00),
    background = Color(0xFFF6F7F4),
    onBackground = Color(0xFF1A1F1C),
    surface = Color(0xFFF6F7F4),
    surfaceContainer = Color(0xFFE7EEE9),
    onSurface = Color(0xFF1A1F1C),
    onSurfaceVariant = Color(0xFF3E4A43),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
)

@Composable
fun PepperwoodTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
