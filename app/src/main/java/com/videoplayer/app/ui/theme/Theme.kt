package com.videoplayer.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// YouTube-inspired dark palette
private val YouTubeDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF0000),          // YouTube red
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF8B0000),
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFAEAEAE),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF313131),
    onSecondaryContainer = Color(0xFFE0E0E0),
    tertiary = Color(0xFF64B5F6),
    background = Color(0xFF0F0F0F),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF212121),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF313131),
    onSurfaceVariant = Color(0xFFBBBBBB),
    outline = Color(0xFF444444),
    error = Color(0xFFCF6679),
)

@Composable
fun VideoPlayerTheme(
    // Always dark — per project rules
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = YouTubeDarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
