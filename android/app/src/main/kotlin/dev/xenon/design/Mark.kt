package dev.xenon.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp

@Composable
fun Mark(size: Dp, modifier: Modifier = Modifier) {
    val blue = XenonTheme.colors.markBlue
    val ink = XenonTheme.colors.markInk
    Canvas(modifier.size(size)) { drawMark(blue, ink) }
}

// Where the screen's mark sits, for the splash's mark to land on, or null when none shows.
var landingSpot: Rect? = null
    private set

// Marks this as where the splash's mark lands while it's on screen.
@Composable
fun Modifier.landsTheSplash(): Modifier {
    DisposableEffect(Unit) { onDispose { landingSpot = null } }
    return onGloballyPositioned { landingSpot = it.boundsInWindow() }
}
