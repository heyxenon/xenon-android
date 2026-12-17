package dev.xenon.voice

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import dev.xenon.design.Look
import dev.xenon.design.Mark
import dev.xenon.design.XenonTheme
import kotlin.math.PI
import kotlin.math.sin

/** Glow is what the orb shows xenon doing: hearing, working, speaking, or nothing. */
enum class Glow { Hearing, Working, Speaking, Still }

/**
 * Orb is xenon's mark in a halo that shows what it does: the halo follows how
 * loud the mic hears, breathes while xenon works, and pulses while it speaks.
 */
@Composable
fun Orb(glow: Glow, level: Float, size: Dp, mark: Dp = size * MARK_SHARE) {
    val colors = XenonTheme.colors
    val loud by animateFloatAsState(
        (level / LOUD).coerceIn(0f, 1f),
        spring(dampingRatio = 0.8f, stiffness = 380f),
        label = "level"
    )
    val time by rememberInfiniteTransition(label = "orb").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(Look.Motion.breathe, easing = LinearEasing)),
        label = "time"
    )

    fun wave(times: Int) = ((sin(2 * PI * time * times) + 1) / 2).toFloat()
    val (scale, light) = when (glow) {
        Glow.Hearing -> (1f + 0.25f * loud) to (0.6f + 0.4f * loud)
        Glow.Working -> (0.85f + 0.15f * wave(1)) to 0.6f
        Glow.Speaking -> (0.95f + 0.13f * wave(2)) to (0.6f + 0.2f * wave(2))
        Glow.Still -> 1f to 0f
    }
    val halo = when (glow) {
        Glow.Hearing -> colors.hear
        Glow.Working -> colors.work
        Glow.Speaking -> colors.speak
        Glow.Still -> Color.Transparent
    }
    Box(Modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
        ) {
            drawCircle(
                Brush.radialGradient(
                    HALO_START to halo.copy(alpha = light),
                    1f to Color.Transparent
                )
            )
        }
        Mark(mark, Modifier.alpha(if (glow == Glow.Still) STILL_ALPHA else 1f))
    }
}

/** glowOf is what voice is doing: nothing while it can't hear, speaking, getting ready or working with nothing heard, or hearing. */
fun glowOf(voice: Voice, working: Boolean) = when {
    voice.line != null -> Glow.Still
    voice.speaking -> Glow.Speaking
    (voice.percent != null || working) && voice.words.isBlank() -> Glow.Working
    else -> Glow.Hearing
}

// A level this loud fills the halo: speech near the mic is about 0.1.
private const val LOUD = 0.1f
private const val MARK_SHARE = 0.8f
private const val HALO_START = 0.6f
private const val STILL_ALPHA = 0.5f
