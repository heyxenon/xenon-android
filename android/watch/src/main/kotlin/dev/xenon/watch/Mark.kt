package dev.xenon.watch

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.xenon.design.Look
import dev.xenon.design.drawMark
import kotlin.math.PI
import kotlin.math.sin

enum class Mood { Still, Breathing, Working }

// The waves are redrawn each frame without recomposing the screen.
@Composable
fun LiveMark(mood: Mood, modifier: Modifier = Modifier) {
    val time = moodTime(mood)
    Canvas(modifier) {
        val wave = sin(time.value)
        val (upper, lower) = when (mood) {
            Mood.Still -> 1f to 1f
            Mood.Breathing -> (1f + BREATH * wave) to (1f + BREATH * wave)
            Mood.Working -> (0.6f - 0.4f * wave) to (0.6f + 0.4f * wave)
        }
        val (blue, white) = if (mood == Mood.Still) Idle to Idle else Blue to White
        drawMark(blue, white, upper.coerceAtMost(MOST), lower.coerceAtMost(MOST))
    }
}

@Composable
fun Mark(modifier: Modifier = Modifier) {
    Canvas(modifier) { drawMark(Blue, White) }
}

// Stays at 0 when the system has turned animations off.
@Composable
private fun moodTime(mood: Mood): State<Float> {
    val context = LocalContext.current
    val reduced =
        remember {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) ==
                0f
        }
    if (reduced || mood == Mood.Still) return remember { mutableFloatStateOf(0f) }
    val period = if (mood == Mood.Working) Look.Motion.pulse else Look.Motion.breathe
    return rememberInfiniteTransition(label = "mark").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(period, easing = LinearEasing)),
        label = "time"
    )
}

private val Blue = Look.dark.markBlue
private val White = Look.dark.markInk
private val Idle = Look.dark.idle.copy(alpha = 0.5f)
private const val BREATH = 0.12f
private const val MOST = 1.15f
