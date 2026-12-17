package com.psj.community.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val PSJBlue = Color(0xFFF01868)
private val PSJRed = Color(0xFFF01868)
private val PSJGold = Color(0xFFF5A12A)
private val PSJBackground = Color(0xFFFFF5F8)

private val DarkColorScheme = darkColorScheme(
    primary = PSJBlue,
    secondary = PSJGold,
    tertiary = PSJRed,
    background = Color(0xFF171317),
    surface = Color(0xFF252025)
)

private val LightColorScheme = lightColorScheme(
    primary = PSJBlue,
    secondary = PSJGold,
    tertiary = PSJRed,
    background = PSJBackground,
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color(0xFF171317),
    onTertiary = Color.White,
    onBackground = Color(0xFF171317),
    onSurface = Color(0xFF171317)
)

@Composable
fun MyComposeApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = PSJBlue.toArgb()
            window.navigationBarColor = PSJBlue.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
            window.setBackgroundDrawableResource(android.R.color.transparent)
        }
    }

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
