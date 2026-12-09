package com.psj.community.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val PSJColorScheme = lightColorScheme(
    primary = Color(0xFFE6005C), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE0EB), onPrimaryContainer = Color(0xFF650027),
    secondary = Color(0xFFFF9A2E), onSecondary = Color(0xFF241300),
    secondaryContainer = Color(0xFFFFE8CF), onSecondaryContainer = Color(0xFF4B2600),
    tertiary = Color(0xFF1A171C), onTertiary = Color.White,
    background = Color(0xFFFFF4F7), onBackground = Color(0xFF262129),
    surface = Color.White, onSurface = Color(0xFF262129),
    surfaceVariant = Color(0xFFF7E9EF), onSurfaceVariant = Color(0xFF625B65),
    outline = Color(0xFFBBAAB2), error = Color(0xFFB3261E), onError = Color.White
)

@Composable
fun MyComposeApplicationTheme(darkTheme: Boolean = false, dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as Activity).window
        window.statusBarColor = Color(0xFFB90049).toArgb()
        window.navigationBarColor = Color(0xFF111014).toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }
    MaterialTheme(colorScheme = PSJColorScheme, typography = Typography, content = content)
}
