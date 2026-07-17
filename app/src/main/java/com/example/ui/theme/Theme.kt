package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = CosmicPrimaryDark,
    secondary = CosmicSecondaryDark,
    tertiary = CosmicTertiaryDark,
    background = CosmicBackgroundDark,
    surface = CosmicSurfaceDark,
    onPrimary = CosmicBackgroundDark,
    onSecondary = CosmicBackgroundDark,
    onTertiary = CosmicBackgroundDark,
    onBackground = CosmicBackgroundLight,
    onSurface = CosmicBackgroundLight,
    surfaceVariant = CosmicSurfaceDark,
    onSurfaceVariant = CosmicBackgroundLight
)

private val LightColorScheme = lightColorScheme(
    primary = CosmicPrimaryLight,
    secondary = CosmicSecondaryLight,
    tertiary = CosmicTertiaryLight,
    background = CosmicBackgroundLight,
    surface = CosmicSurfaceLight,
    onPrimary = CosmicSurfaceLight,
    onSecondary = CosmicSurfaceLight,
    onTertiary = CosmicSurfaceLight,
    onBackground = CosmicBackgroundDark,
    onSurface = CosmicBackgroundDark,
    surfaceVariant = CosmicBackgroundLight,
    onSurfaceVariant = CosmicBackgroundDark
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Enforce our custom premium theme style by default
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
