package dev.xenon.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

// drawMark draws xenon's mark, its upper and lower waves risen by those times their full height.
fun DrawScope.drawMark(blue: Color, ink: Color, upper: Float = 1f, lower: Float = 1f) {
    val ratio = size.minDimension / GRID
    translate(size.width / 2 - CENTRE * ratio, size.height / 2 - CENTRE * ratio) {
        scale(ratio, ratio, Offset.Zero) {
            drawPath(wave(upper), blue, style = Pen)
            drawPath(wave(-lower), ink, style = Pen)
        }
    }
}

private fun wave(rise: Float) = Path().apply {
    moveTo(24f, CENTRE)
    lineTo(38f, CENTRE)
    cubicTo(78f, CENTRE, 84f, CENTRE - 100f * rise, CENTRE, CENTRE)
    cubicTo(156f, CENTRE + 100f * rise, 162f, CENTRE, 202f, CENTRE)
    lineTo(216f, CENTRE)
}

private const val GRID = 240f
private const val CENTRE = 120f
private val Pen = Stroke(width = 18f, cap = StrokeCap.Round)
