package dev.xenon.tools.screen.cursor

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.animation.PathInterpolator
import dev.xenon.tools.screen.cursor.CursorLook.ACCENT
import kotlin.math.hypot

// CursorView draws each frame from the clock, in screen pixels, until the
// cursor has faded.
class CursorView(context: Context, private val gone: () -> Unit) : View(context) {
    // A drag's stroke isn't eased, since the finger moves at an even pace.
    private class Move(
        val from: PointF,
        val to: PointF,
        val start: Long,
        val millis: Long,
        val eased: Boolean
    )

    private sealed class Effect(val start: Long, val millis: Long) {
        class Ripple(val at: PointF, start: Long) : Effect(start, CursorLook.RIPPLE_MS)

        class Trail(val from: PointF, start: Long, val strokeMillis: Long) :
            Effect(start, strokeMillis + CursorLook.TRAIL_FADE_MS)

        class Pinch(val at: PointF, val out: Boolean, start: Long, val strokeMillis: Long) :
            Effect(start, strokeMillis + CursorLook.TRAIL_FADE_MS)

        class Chip(val at: PointF, val key: String?, start: Long) :
            Effect(start, CursorLook.CHIP_FADE_MS * 2 + CursorLook.CHIP_STAY_MS)
    }

    private val dp = resources.displayMetrics.density
    private val ease = PathInterpolator(0.2f, 0f, 0f, 1f)

    // dot outlasts the fade, so the next glide starts where the last action
    // was.
    private var dot: Move? = null
    private var dotShown = false
    private var dotShownAt = 0L
    private var frameShownAt = NOT_YET
    private var effect: Effect? = null
    private var fadeAt = NEVER

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
            RadialGradient(
                0f,
                0f,
                CursorLook.HALO_RADIUS * dp,
                withAlpha(ACCENT, CursorLook.HALO_ALPHA),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
    }
    private val chipText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = CursorLook.CHIP_TEXT
        textSize = CursorLook.CHIP_TEXT_SIZE * dp
    }
    private var edgeGlows = emptyList<Pair<RectF, Paint>>()
    private val place = IntArray(2)

    // glideTo returns how long the dot takes to arrive; a null at, for a key,
    // shows only the frame.
    fun glideTo(at: PointF?): Long {
        val now = SystemClock.uptimeMillis()
        if (frameShownAt == NOT_YET) frameShownAt = now
        val millis = if (at == null) 0 else moveDot(at, now)
        // The effect sets a later fade; this one is for when none plays.
        fadeAt = now + millis + CursorLook.IDLE_MS
        invalidate()
        return millis
    }

    // moveDot fades the first dot, or any with reduced motion, in at the target
    // instead of gliding.
    private fun moveDot(at: PointF, now: Long): Long {
        val from = dotAt(now)
        if (!dotShown) dotShownAt = now
        dotShown = true
        if (from == null || reducedMotion()) {
            dot = Move(at, at, now, 0, eased = false)
            dotShownAt = now
            return 0
        }
        val millis = glideMillis(hypot(at.x - from.x, at.y - from.y) / dp)
        dot = Move(from, at, now, millis, eased = true)
        return millis
    }

    // ripple keeps the cursor up for a long press until it lets go.
    fun ripple(at: PointF, heldMillis: Long) {
        val ripple = Effect.Ripple(at, SystemClock.uptimeMillis())
        play(ripple, lasting = maxOf(ripple.millis, heldMillis))
    }

    fun drag(from: PointF, to: PointF, millis: Long) {
        val now = SystemClock.uptimeMillis()
        val stroke = if (reducedMotion()) 0 else millis
        dot = Move(from, to, now, stroke, eased = false)
        play(Effect.Trail(from, now, stroke))
    }

    fun pinch(at: PointF, out: Boolean, millis: Long) {
        val stroke = if (reducedMotion()) 0 else millis
        play(Effect.Pinch(at, out, SystemClock.uptimeMillis(), stroke))
    }

    // chip shows a key's name, or a caret for typing; it never shows typed
    // text, which may be a password.
    fun chip(key: String?) {
        val now = SystemClock.uptimeMillis()
        val at = shownDotAt(now) ?: PointF(place[0] + width / 2f, place[1] + height / 2f)
        play(Effect.Chip(at, key, now))
    }

    private fun play(next: Effect, lasting: Long = next.millis) {
        effect = next
        fadeAt = next.start + lasting + CursorLook.IDLE_MS
        invalidate()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        edgeGlows = edgeGlows(width.toFloat(), height.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val faded = progress(now, fadeAt, CursorLook.FADE_MS)
        if (faded >= 1f) {
            forget()
            post(gone)
            return
        }
        val shown = 1f - faded
        drawFrame(canvas, shown * progress(now, frameShownAt, CursorLook.APPEAR_MS))
        // The window may not start at the screen's corner, as beside a cutout.
        getLocationOnScreen(place)
        canvas.translate(-place[0].toFloat(), -place[1].toFloat())
        effect?.let { drawEffect(canvas, it, now, shown) }
        shownDotAt(now)?.let {
            drawDot(canvas, it, shown * progress(now, dotShownAt, CursorLook.APPEAR_MS))
        }
        postInvalidateOnAnimation()
    }

    private fun forget() {
        dotShown = false
        effect = null
        frameShownAt = NOT_YET
        fadeAt = NEVER
    }

    private fun shownDotAt(now: Long): PointF? = if (dotShown) dotAt(now) else null

    private fun dotAt(now: Long): PointF? {
        val move = dot ?: return null
        var part = progress(now, move.start, move.millis)
        if (move.eased) part = ease.getInterpolation(part)
        return PointF(
            move.from.x + (move.to.x - move.from.x) * part,
            move.from.y + (move.to.y - move.from.y) * part
        )
    }

    private fun drawDot(canvas: Canvas, at: PointF, alpha: Float) {
        canvas.save()
        canvas.translate(at.x, at.y)
        halo.alpha = (alpha * 255).toInt()
        canvas.drawCircle(0f, 0f, CursorLook.HALO_RADIUS * dp, halo)
        drawRimmedDot(canvas, PointF(0f, 0f), CursorLook.DOT_RADIUS, alpha)
        canvas.restore()
    }

    // The white rim shows on any background.
    private fun drawRimmedDot(canvas: Canvas, at: PointF, radius: Float, alpha: Float) {
        fill.color = withAlpha(CursorLook.RIM, alpha)
        canvas.drawCircle(at.x, at.y, (radius + CursorLook.RIM_WIDTH) * dp, fill)
        fill.color = withAlpha(ACCENT, alpha)
        canvas.drawCircle(at.x, at.y, radius * dp, fill)
    }

    private fun drawFrame(canvas: Canvas, alpha: Float) {
        for ((edge, glow) in edgeGlows) {
            glow.alpha = (alpha * 255).toInt()
            canvas.drawRect(edge, glow)
        }
        val inset = CursorLook.FRAME_WIDTH * dp / 2
        line.strokeWidth = CursorLook.FRAME_WIDTH * dp
        line.color = withAlpha(ACCENT, CursorLook.FRAME_ALPHA * alpha)
        canvas.drawRect(inset, inset, width - inset, height - inset, line)
    }

    private fun drawEffect(canvas: Canvas, effect: Effect, now: Long, alpha: Float) {
        val part = progress(now, effect.start, effect.millis)
        if (part >= 1f) return
        when (effect) {
            is Effect.Ripple -> drawRipple(canvas, effect, part, alpha)
            is Effect.Trail -> drawTrail(canvas, effect, now, alpha)
            is Effect.Pinch -> drawPinch(canvas, effect, now, alpha)
            is Effect.Chip -> drawChip(canvas, effect, now, alpha)
        }
    }

    private fun drawRipple(canvas: Canvas, ripple: Effect.Ripple, part: Float, alpha: Float) {
        val grown = if (reducedMotion()) 1f else ease.getInterpolation(part)
        val radius =
            CursorLook.DOT_RADIUS + (CursorLook.RIPPLE_END_RADIUS - CursorLook.DOT_RADIUS) * grown
        line.strokeWidth = CursorLook.RIPPLE_WIDTH * dp
        line.color = withAlpha(ACCENT, (1f - part) * alpha)
        canvas.drawCircle(ripple.at.x, ripple.at.y, radius * dp, line)
    }

    private fun drawTrail(canvas: Canvas, trail: Effect.Trail, now: Long, alpha: Float) {
        val end = dotAt(now) ?: return
        val fading = progress(now, trail.start + trail.strokeMillis, CursorLook.TRAIL_FADE_MS)
        line.strokeWidth = CursorLook.TRAIL_WIDTH * dp
        line.color = withAlpha(ACCENT, CursorLook.TRAIL_ALPHA * (1f - fading) * alpha)
        canvas.drawLine(trail.from.x, trail.from.y, end.x, end.y, line)
    }

    private fun drawPinch(canvas: Canvas, pinch: Effect.Pinch, now: Long, alpha: Float) {
        val moved = ease.getInterpolation(progress(now, pinch.start, pinch.strokeMillis))
        val fading = progress(now, pinch.start + pinch.strokeMillis, CursorLook.TRAIL_FADE_MS)
        val (from, to) = if (pinch.out) {
            CursorLook.PINCH_NEAR to CursorLook.PINCH_FAR
        } else {
            CursorLook.PINCH_FAR to
                CursorLook.PINCH_NEAR
        }
        val apart = (from + (to - from) * moved) * dp
        for (side in listOf(-apart, apart)) {
            drawRimmedDot(
                canvas,
                PointF(pinch.at.x + side, pinch.at.y),
                CursorLook.PINCH_DOT_RADIUS,
                (1f - fading) * alpha
            )
        }
    }

    private fun drawChip(canvas: Canvas, chip: Effect.Chip, now: Long, alpha: Float) {
        val fadingIn = progress(now, chip.start, CursorLook.CHIP_FADE_MS)
        val fadingOut =
            progress(
                now,
                chip.start + CursorLook.CHIP_FADE_MS + CursorLook.CHIP_STAY_MS,
                CursorLook.CHIP_FADE_MS
            )
        val shown = fadingIn * (1f - fadingOut) * alpha
        val padding = CursorLook.CHIP_PADDING * dp
        val inside = if (chip.key !=
            null
        ) {
            chipText.measureText(chip.key)
        } else {
            CursorLook.CARET_WIDTH * dp
        }
        val chipWidth = inside + padding * 2
        val chipHeight = CursorLook.CHIP_HEIGHT * dp
        val left = minOf(chip.at.x + CursorLook.CHIP_OFFSET * dp, place[0] + width - chipWidth)
        val top = minOf(chip.at.y + CursorLook.CHIP_OFFSET * dp, place[1] + height - chipHeight)
        val box = RectF(left, top, left + chipWidth, top + chipHeight)
        fill.color = withAlpha(CursorLook.CHIP, shown)
        canvas.drawRoundRect(box, CursorLook.CHIP_RADIUS * dp, CursorLook.CHIP_RADIUS * dp, fill)
        if (chip.key != null) {
            chipText.alpha = (shown * 255).toInt()
            val baseline = box.centerY() - (chipText.ascent() + chipText.descent()) / 2
            canvas.drawText(chip.key, box.left + padding, baseline, chipText)
            return
        }
        val blinkedOff =
            !reducedMotion() && (now - chip.start) / CursorLook.CARET_BLINK_MS % 2 == 1L
        if (blinkedOff) return
        fill.color = withAlpha(CursorLook.CHIP_TEXT, shown)
        val caretHeight = CursorLook.CARET_HEIGHT * dp
        canvas.drawRect(
            box.left + padding,
            box.centerY() - caretHeight / 2,
            box.right - padding,
            box.centerY() + caretHeight / 2,
            fill
        )
    }

    private fun edgeGlows(width: Float, height: Float): List<Pair<RectF, Paint>> {
        val depth = CursorLook.FRAME_GLOW * dp
        val glow = withAlpha(ACCENT, CursorLook.FRAME_GLOW_ALPHA)

        fun band(edge: RectF, fromX: Float, fromY: Float, toX: Float, toY: Float) = edge to
            Paint().apply {
                shader =
                    LinearGradient(
                        fromX,
                        fromY,
                        toX,
                        toY,
                        glow,
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
            }
        return listOf(
            band(RectF(0f, 0f, width, depth), 0f, 0f, 0f, depth),
            band(RectF(0f, height - depth, width, height), 0f, height, 0f, height - depth),
            band(RectF(0f, 0f, depth, height), 0f, 0f, depth, 0f),
            band(RectF(width - depth, 0f, width, height), width, 0f, width - depth, 0f)
        )
    }

    companion object {
        private const val NOT_YET = -1L
        private const val NEVER = Long.MAX_VALUE

        private fun glideMillis(distance: Float): Long {
            if (distance < 1f) return 0
            val millis =
                (CursorLook.GLIDE_SHORTEST_MS + distance * CursorLook.GLIDE_MS_PER_DP).toLong()
            return millis.coerceAtMost(CursorLook.GLIDE_LONGEST_MS)
        }

        // Android's "Remove animations" is its reduce motion setting.
        private fun reducedMotion() =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()

        private fun progress(now: Long, start: Long, millis: Long): Float {
            if (now < start) return 0f
            if (millis <= 0) return 1f
            return ((now - start).toFloat() / millis).coerceAtMost(1f)
        }

        private fun withAlpha(color: Int, alpha: Float): Int {
            val scaled = (Color.alpha(color) * alpha.coerceIn(0f, 1f)).toInt()
            return Color.argb(scaled, Color.red(color), Color.green(color), Color.blue(color))
        }
    }
}
