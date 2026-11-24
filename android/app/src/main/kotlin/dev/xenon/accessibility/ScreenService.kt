package dev.xenon.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Path
import android.graphics.PointF
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.window.layout.WindowMetricsCalculator
import dev.xenon.access.Setting
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// ScreenAccess is what every screen tool needs: this service switched on.
val ScreenAccess = Setting(
    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
    "screen control. On a sideloaded build, Settings may block it until the person taps " +
        "Allow restricted settings in Xenon's App info",
) { ScreenService.running }

// ScreenService reads the screen and touches it for the screen tools.
class ScreenService : AccessibilityService() {
    @Volatile private var latest: ScreenContent? = null

    override fun onServiceConnected() {
        service = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        service = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    // read reads the app in front, which becomes the latest screen.
    fun read(): ScreenContent {
        val root = rootInActiveWindow ?: error("The screen can't be read right now. Try again.")
        val content = ScreenContent.read(root)
        latest = content
        return content
    }

    // settled reads the screen once two reads in a row match, so an action's
    // result shows rather than the screen mid-change.
    fun settled(): ScreenContent {
        val until = SystemClock.uptimeMillis() + SETTLE_LIMIT_MS
        var shown: ScreenContent
        var again = read()
        do {
            Thread.sleep(SETTLE_STEP_MS)
            shown = again
            again = read()
        } while (again != shown && SystemClock.uptimeMillis() < until)
        return again
    }

    // element finds a ref or label on the latest screen.
    fun element(target: String): ScreenContent.Element {
        val screen = latest ?: error("Read the screen first.")
        return screen.find(target)
    }

    // focusedField is the text field that has focus, for typing into it.
    fun focusedField(): AccessibilityNodeInfo {
        val field = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (field == null || !field.isEditable) error("No text field is focused. Tap one first.")
        return field
    }

    // pixels turns a place given as 0 to 1000 across and down the whole display
    // into pixels.
    fun pixels(x: Int, y: Int): PointF {
        val size = WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(this).bounds
        return PointF(x * size.width() / SPAN.toFloat(), y * size.height() / SPAN.toFloat())
    }

    // tap touches a place in screen pixels, holding it for millis; a hold
    // shorter than a tap is a tap.
    fun tap(at: PointF, millis: Long = TAP_MS) {
        swipe(at, at, maxOf(millis, TAP_MS))
    }

    // swipe moves one finger in a straight line, in screen pixels.
    fun swipe(from: PointF, to: PointF, millis: Long = SWIPE_MS) {
        val gesture = GestureDescription.Builder().addStroke(stroke(from, to, millis)).build()
        perform(gesture, millis)
    }

    private fun stroke(from: PointF, to: PointF, millis: Long): StrokeDescription {
        val path = Path()
        path.moveTo(from.x, from.y)
        path.lineTo(to.x, to.y)
        return StrokeDescription(path, 0, millis)
    }

    // perform dispatches a gesture and waits for its fingers to lift.
    private fun perform(gesture: GestureDescription, millis: Long) {
        val done = CompletableFuture<Boolean>()
        val callback = object : GestureResultCallback() {
            override fun onCompleted(description: GestureDescription) {
                done.complete(true)
            }

            override fun onCancelled(description: GestureDescription) {
                done.complete(false)
            }
        }
        val sent = dispatchGesture(gesture, callback, null)
        check(sent) { "The gesture couldn't be sent." }
        check(done.get(millis + GESTURE_WAIT_MS, TimeUnit.MILLISECONDS)) { "The gesture was cancelled." }
    }

    companion object {
        private const val SPAN = 1_000
        private const val TAP_MS = 50L
        private const val SWIPE_MS = 300L
        private const val SETTLE_STEP_MS = 120L
        private const val SETTLE_LIMIT_MS = 1_500L
        private const val GESTURE_WAIT_MS = 2_000L

        @Volatile private var service: ScreenService? = null

        val running get() = service != null

        // ready returns the service once the screen is unlocked. The gate has
        // already checked that it's running.
        fun ready(): ScreenService {
            val service = checkNotNull(service)
            if (service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) error("The screen is locked. Ask the person to unlock it.")
            return service
        }
    }
}
