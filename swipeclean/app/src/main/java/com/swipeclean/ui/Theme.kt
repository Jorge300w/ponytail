package com.swipeclean.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Verde solo para "Conservar" y rojo solo para "Eliminar". */
val KeepGreen = Color(0xFF2ECC71)
val DeleteRed = Color(0xFFE74C3C)

private val Light = lightColorScheme(
    primary = Color(0xFF4A6FA5),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFDCE5F2),
    background = Color(0xFFF3F4F6),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE6E7EA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DB8E0),
    onPrimary = Color(0xFF10233D),
    secondaryContainer = Color(0xFF2B3A50),
    background = Color(0xFF0E0F11),
    surface = Color(0xFF18191C),
    surfaceVariant = Color(0xFF26282C),
)

@Composable
fun SwipeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
