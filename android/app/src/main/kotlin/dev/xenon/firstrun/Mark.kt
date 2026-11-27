package dev.xenon.firstrun

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import dev.xenon.design.XenonTheme

@Composable
fun Mark(size: Dp, modifier: Modifier = Modifier) {
    val blue = XenonTheme.colors.markBlue
    val ink = XenonTheme.colors.markInk
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / VIEW_BOX, pivot = center) {
            translate(center.x - VIEW_BOX / 2, center.y - VIEW_BOX / 2) {
                drawPath(Upper, blue, style = Pen)
                drawPath(Lower, ink, style = Pen)
            }
        }
    }
}

private const val VIEW_BOX = 240f
private val Pen = Stroke(width = 18f, cap = StrokeCap.Round)
private val Upper = PathParser().parsePathString("M24 120h14c40 0 46-100 82 0s42 0 82 0h14").toPath()
private val Lower = PathParser().parsePathString("M24 120h14c40 0 46 100 82 0s42 0 82 0h14").toPath()

// Where the screen's mark sits, for the splash's mark to land on, or null when none shows.
var landingSpot: Rect? = null
    private set

// Marks this as where the splash's mark lands while it's on screen.
@Composable
fun Modifier.landsTheSplash(): Modifier {
    DisposableEffect(Unit) { onDispose { landingSpot = null } }
    return onGloballyPositioned { landingSpot = it.boundsInWindow() }
}
