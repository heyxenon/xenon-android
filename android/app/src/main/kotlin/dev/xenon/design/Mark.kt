package dev.xenon.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

// The lower wave takes the text colour, so the mark shows on light and dark.
@Composable
fun Mark(size: Dp, modifier: Modifier = Modifier) {
    val blue = if (isSystemInDarkTheme()) DarkBlue else LightBlue
    val ink = MaterialTheme.colorScheme.onSurface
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
private val DarkBlue = Color(0xFF5B8CFF)
private val LightBlue = Color(0xFF2060E0)
