package dev.xenon.watch

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.xenon.design.Look
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

@Composable
fun WatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}

private val Colors = ColorScheme(
    primary = Look.dark.brand,
    onPrimary = Look.dark.onStrong,
    background = Color.Black,
)
