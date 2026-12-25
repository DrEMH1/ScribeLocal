package com.scribelocal.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightScheme = lightColorScheme(
    primary = Color(0xFF00695C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA7F2E8),
    onPrimaryContainer = Color(0xFF00201C),
    secondaryContainer = Color(0xFFCFE6E2),
    tertiaryContainer = Color(0xFFFFDDB5),
    errorContainer = Color(0xFFFFDAD6),
    background = Color(0xFFF7FBFA),
    surface = Color(0xFFF7FBFA)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF80CBC4),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005048),
    onPrimaryContainer = Color(0xFFA7F2E8),
    secondaryContainer = Color(0xFF344B48),
    tertiaryContainer = Color(0xFF5A4220),
    errorContainer = Color(0xFF8C1D18),
    background = Color(0xFF101414),
    surface = Color(0xFF101414)
)

@Composable
fun ScribeTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content
    )
}
