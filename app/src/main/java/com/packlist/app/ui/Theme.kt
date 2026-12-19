package com.packlist.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C58), onPrimary = Color.White,
    primaryContainer = Color(0xFFC4E9E5), onPrimaryContainer = Color(0xFF00201E),
    secondary = Color(0xFF8A5300), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDDB3), onSecondaryContainer = Color(0xFF2B1700),
    tertiary = Color(0xFF8A5300), onTertiary = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF86D4CD), onPrimary = Color(0xFF003734),
    primaryContainer = Color(0xFF0B4F4B), onPrimaryContainer = Color(0xFFC4E9E5),
    secondary = Color(0xFFFFB95C), onSecondary = Color(0xFF492900),
    secondaryContainer = Color(0xFF684000), onSecondaryContainer = Color(0xFFFFDDB3),
    tertiary = Color(0xFFFFB95C), onTertiary = Color(0xFF492900),
)

@Composable
fun PackListTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
