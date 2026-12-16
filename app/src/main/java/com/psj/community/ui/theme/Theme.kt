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

private val PSJBlue = Color(0xFF174A91)
private val PSJRed = Color(0xFFD71920)
private val PSJGold = Color(0xFFFFC857)
private val PSJBackground = Color(0xFFF4F6FA)

private val DarkColorScheme = darkColorScheme(
    primary = PSJBlue,
    secondary = PSJGold,
    tertiary = PSJRed,
    background = Color(0xFF111827),
    surface = Color(0xFF1F2937)
)

private val LightColorScheme = lightColorScheme(
    primary = PSJBlue,
    secondary = PSJGold,
    tertiary = PSJRed,
    background = PSJBackground,
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color(0xFF172B4D),
    onTertiary = Color.White,
    onBackground = Color(0xFF172B4D),
    onSurface = Color(0xFF172B4D)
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
