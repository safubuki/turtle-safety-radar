package com.turtlesafety.radar.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF176B58),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8EEE5),
    onPrimaryContainer = Color(0xFF113E34),
    secondary = Color(0xFF53665D),
    secondaryContainer = Color(0xFFE6ECE5),
    onSecondaryContainer = Color(0xFF253C32),
    tertiary = Color(0xFF8B6126),
    tertiaryContainer = Color(0xFFFFEDD0),
    onTertiaryContainer = Color(0xFF49320C),
    background = Color(0xFFF5F6F2),
    onBackground = Color(0xFF202B25),
    surface = Color(0xFFFCFDF9),
    onSurface = Color(0xFF202B25),
    surfaceVariant = Color(0xFFE8EDE6),
    onSurfaceVariant = Color(0xFF506058),
    outline = Color(0xFF748078),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CD5BF),
    onPrimary = Color(0xFF093E30),
    primaryContainer = Color(0xFF19513F),
    onPrimaryContainer = Color(0xFFD8EEE5),
    secondary = Color(0xFFBACCBF),
    tertiary = Color(0xFFEBC383),
    background = Color(0xFF131C17),
    surface = Color(0xFF1B251F),
    onSurface = Color(0xFFE1E8DF),
    onBackground = Color(0xFFE1E8DF),
    surfaceVariant = Color(0xFF35443B),
    onSurfaceVariant = Color(0xFFBDCEC2),
)

@Composable
fun TurtleSafetyRadarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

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
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}
