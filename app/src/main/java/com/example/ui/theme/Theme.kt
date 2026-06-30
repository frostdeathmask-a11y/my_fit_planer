package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = BentoPurplePrimary,
    secondary = BentoPurpleSecondary,
    tertiary = BentoPurpleTertiary,
    background = BentoBgDark,
    surface = BentoSurfaceDark,
    onPrimary = Color.White,
    onSecondary = BentoPurpleDark,
    onTertiary = BentoPurpleDark,
    onBackground = BentoTextLight,
    onSurface = BentoTextLight,
    surfaceVariant = BentoSoftSurfaceDark,
    onSurfaceVariant = BentoTextMutedLight,
    outline = BentoBorderDark
)

private val LightColorScheme = lightColorScheme(
    primary = BentoPurplePrimary,
    secondary = BentoPurpleSecondary,
    tertiary = BentoPurpleTertiary,
    background = BentoBgLight,
    surface = BentoSurfaceLight,
    onPrimary = Color.White,
    onSecondary = BentoPurpleDark,
    onTertiary = BentoPurpleDark,
    onBackground = BentoTextDark,
    onSurface = BentoTextDark,
    surfaceVariant = BentoSoftSurfaceLight,
    onSurfaceVariant = BentoTextMutedDark,
    outline = BentoBorderLight
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(), // Support system-wide theme preference
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
