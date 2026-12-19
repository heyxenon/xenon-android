package dev.xenon.tools.screen.cursor

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.PointF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

// Cursor shows the person where and how xenon acts, in an accessibility overlay
// that needs no other permission.
class Cursor(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windows = service.getSystemService(WindowManager::class.java)

    // view and onScreen belong to the main thread.
    private var view: CursorView? = null
    private var onScreen = false

    fun tap(at: PointF, heldMillis: Long = 0) = act(at) { ripple(at, heldMillis) }

    fun drag(from: PointF, to: PointF, millis: Long) = act(from) { drag(from, to, millis) }

    fun pinch(at: PointF, out: Boolean, millis: Long) = act(at) { pinch(at, out, millis) }

    fun type(field: PointF) = act(field) { chip(key = null) }

    fun key(name: String) = act(null) { chip(name) }

    // outOfSight hides the cursor while take runs, so the tools' screenshots
    // show only the apps.
    fun <T> outOfSight(take: () -> T): T {
        val wasShown = onMain(::hide) == true
        try {
            return take()
        } finally {
            if (wasShown) onMain(::shown)
        }
    }

    // act waits only for the glide, so an action is never held up for long.
    private fun act(at: PointF?, effect: CursorView.() -> Unit) {
        val glide = onMain { shown().glideTo(at) } ?: 0L
        Thread.sleep(glide)
        main.post { view?.effect() }
    }

    private fun shown(): CursorView {
        val shown = view ?: CursorView(service) { hide() }.also { view = it }
        if (!onScreen) {
            windows.addView(shown, layout())
            onScreen = true
        }
        return shown
    }

    // hide removes the window at once, so the next screenshot can't catch it.
    private fun hide(): Boolean {
        if (!onScreen) return false
        windows.removeViewImmediate(view)
        onScreen = false
        return true
    }

    // layout covers the whole screen, bars and cutouts too, and lets every
    // touch through.
    private fun layout() = LayoutParams(
        LayoutParams.MATCH_PARENT,
        LayoutParams.MATCH_PARENT,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        title = "xenon cursor"
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.P
        ) {
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
    }

    // onMain gives null on a failure or a busy main thread, since the cursor
    // must never fail an action.
    private fun <T> onMain(block: () -> T): T? {
        val result = CompletableFuture<T>()
        main.post {
            try {
                result.complete(block())
            } catch (failure: RuntimeException) {
                result.completeExceptionally(failure)
            }
        }
        // An interrupt still ends the call, as when its turn was stopped.
        return try {
            result.get(MAIN_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            null
        } catch (_: ExecutionException) {
            null
        }
    }

    private companion object {
        const val MAIN_WAIT_MS = 500L
    }
}
