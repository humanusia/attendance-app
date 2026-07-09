package com.attendance.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// ─── Brand Colors ─────────────────────────────────────────

private val BrandPrimaryLight = Color(0xFF1976D2)
private val BrandSecondaryLight = Color(0xFF26A69A)
private val BrandError = Color(0xFFD32F2F)
private val BrandSuccess = Color(0xFF43A047)
private val BrandWarning = Color(0xFFFFA726)

private val BrandPrimaryDark = Color(0xFF90CAF9)
private val BrandSecondaryDark = Color(0xFF80CBC4)

private val LightBackground = Color(0xFFF5F5F5)
private val DarkBackground = Color(0xFF121212)

// ─── Color Schemes ────────────────────────────────────────

private val LightColorScheme = lightColorScheme(
    primary = BrandPrimaryLight,
    secondary = BrandSecondaryLight,
    error = BrandError,
    background = LightBackground,
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFF212121),
    onSurface = Color(0xFF212121)
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandPrimaryDark,
    secondary = BrandSecondaryDark,
    error = Color(0xFFEF5350),
    background = DarkBackground,
    surface = Color(0xFF1E1E1E),
    onPrimary = Color(0xFF212121),
    onSecondary = Color(0xFF212121),
    onBackground = Color(0xFFEEEEEE),
    onSurface = Color(0xFFEEEEEE)
)

// ─── Theme ────────────────────────────────────────────────

@Composable
fun AttendanceAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    // Edge-to-edge status bar
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}

// ─── Reusable Semantic Colors ─────────────────────────────

object AppColors {
    val secureGreen = BrandSuccess
    val warningYellow = BrandWarning
    val dangerRed = BrandError
    val primaryBlue = BrandPrimaryLight
}
