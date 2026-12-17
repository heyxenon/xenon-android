package dev.xenon.tools.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.window.layout.WindowMetricsCalculator
import dev.xenon.access.Setting
import dev.xenon.accessibility.Presser
import dev.xenon.devices.failure
import dev.xenon.shared.R
import dev.xenon.tools.screen.cursor.Cursor
import dev.xenon.tools.screen.guard.failIfPermissionPrompt
import dev.xenon.tools.screen.read.ScreenContent
import dev.xenon.tools.screen.read.picture
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject

// ScreenAccess is what every screen tool needs: this service switched on.
val ScreenAccess = Setting(
    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
    R.string.access_screen_control
) { ScreenService.running }

// ScreenService serves the screen tools and remote control, so Accessibility settings list xenon once.
class ScreenService : AccessibilityService() {
    // latest is the latest screen read, whose refs the tools take.
    @Volatile var latest: ScreenContent? = null
        private set

    // meant is the app the latest screen read, so tools act where the model looked.
    @Volatile private var meant: String? = null

    override fun onServiceConnected() {
        service = this
        Presser.on(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        service = null
        Presser.off()
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    // read reads the app in front, which becomes the latest screen.
    fun read(): ScreenContent = readOrNull() ?: throw failure("tools.no_window")

    // readOrNull is read, or null while no window is in front, as between two
    // windows.
    private fun readOrNull(): ScreenContent? {
        val root = frontRoot() ?: return null
        val content = ScreenContent.read(root, inFront(root))
        latest = content
        meant = root.packageName?.toString()
        return content
    }

    // frontRoot is the app in front. It falls back to the window list, as
    // Android sometimes has no active window while windows change, and leaves
    // out xenon's own screen: the person asks from it about the app behind.
    internal fun frontRoot(): AccessibilityNodeInfo? {
        val active = rootInActiveWindow ?: windows.firstOrNull { it.isActive || it.isFocused }?.root
        if (active == null || active.packageName?.toString() != packageName) return active
        val apps =
            windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.mapNotNull {
                it.root
            }
        return apps.firstOrNull { it.packageName?.toString() != packageName }
    }

    // acting fails before any input when the target can't come forward, so nothing lands elsewhere.
    fun acting() {
        val target =
            meant ?: frontRoot()?.packageName?.toString() ?: throw failure("tools.no_window")
        val front = rootInActiveWindow?.packageName?.toString() ?: return
        if (front == target) return
        packageManager.getLaunchIntentForPackage(target)?.let {
            startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (!until(APP_START_LIMIT_MS) { rootInActiveWindow?.packageName == target }) {
            throw failure(
                "tools.not_target",
                "front" to appName(front),
                "target" to appName(target)
            )
        }
    }

    // inFront names the app in front as the other platforms do: “Window title”
    // — App, or only the app's name when its window has no title of its own.
    private fun inFront(root: AccessibilityNodeInfo): String {
        val name = appName(root.packageName?.toString().orEmpty())
        val title = root.window?.title?.toString().orEmpty()
        if (title.isEmpty() || title == name) return name
        return "“$title” — $name"
    }

    // frontPackage is the package of the app in front, or "" while none can be read.
    fun frontPackage(): String = frontRoot()?.packageName?.toString().orEmpty()

    // appName is the app's name, or its package for one that has gone.
    fun appName(app: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(app, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        app
    }

    // settled waits for the screen to hold still, so a tap's result shows, not the screen before it.
    fun settled(): ScreenContent {
        var shown: ScreenContent? = null
        var steady: ScreenContent? = null
        var steadySince = SystemClock.uptimeMillis()
        until(SETTLE_LIMIT_MS) {
            // Between two windows there may be none to read, which is a change too.
            val again = readOrNull()
            if (again == null || again != shown || again.elements.isEmpty()) {
                shown = again
                steadySince = SystemClock.uptimeMillis()
            } else if (SystemClock.uptimeMillis() - steadySince >= STEADY_MS) {
                steady = again
            }
            steady != null
        }
        return steady ?: shown ?: read()
    }

    // look is the screen as every screen tool returns it: the elements once
    // they settle, then a picture. A part that can't be had is said in
    // screen_error, so a look never fails the tool, whose action is done.
    fun look(result: JSONObject = JSONObject(), read: () -> ScreenContent = ::settled): JSONObject {
        val missing = mutableListOf<String>()
        noted(missing, "no elements") { read().json(result) }
        if (!stepping) {
            noted(missing, "no picture") {
                picture { missing += it }?.let { result.put("picture", it) }
                    ?: missing.add("no picture: Android gave none")
            }
        }
        if (missing.isNotEmpty()) result.put("screen_error", missing.joinToString("; "))
        return result
    }

    // stepping is true while do takes its steps, which take no picture: do takes one at the end.
    @Volatile private var stepping = false

    fun <T> withoutPictures(step: () -> T): T {
        stepping = true
        try {
            return step()
        } finally {
            stepping = false
        }
    }

    // looked is an acting tool's result: what it did, what it checked, then
    // the screen.
    fun looked(did: String, checked: String? = null): JSONObject =
        look(JSONObject().put("did", did).putOpt("checked", checked))

    // noted runs part of a look, and notes why it failed instead of throwing.
    // A stopped call still stops.
    private fun noted(missing: MutableList<String>, what: String, part: () -> Unit) {
        try {
            part()
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            missing += "$what: ${e.message}"
        }
    }

    // until polls done for up to limitMs and says whether it came true.
    private fun until(limitMs: Long, done: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + limitMs
        while (!done()) {
            if (SystemClock.uptimeMillis() >= end) return false
            Thread.sleep(SETTLE_STEP_MS)
        }
        return true
    }

    // waitFor reads the screen until an element's label holds the text.
    fun waitFor(text: String) {
        if (!until(WAIT_LIMIT_MS) { shows(text) }) {
            throw failure(
                "tools.text_didnt_appear",
                "text" to text
            )
        }
    }

    // shows is whether an element's label holds the text. While no window can
    // be read, as between two windows, it doesn't yet.
    private fun shows(text: String): Boolean {
        val screen = readOrNull() ?: return false
        return screen.elements.values.any { it.label.contains(text, ignoreCase = true) }
    }

    // shown waits for the app to come to the front; something else that stays in front fails it.
    fun shown(packageName: String, name: String): ScreenContent {
        until(APP_START_LIMIT_MS) { frontPackage() == packageName }
        val screen = settled()
        if (frontPackage() != packageName) throw failure("tools.not_in_front", "title" to name)
        return screen
    }

    // element finds a ref or label on the latest screen.
    fun element(target: String): ScreenContent.Element =
        (latest ?: ScreenContent("", emptyMap())).find(target)

    // focusedField is the text field that has focus, for typing into it.
    fun focusedField(): AccessibilityNodeInfo {
        failIfPermissionPrompt()
        val field = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (field == null || !field.isEditable) throw failure("tools.no_text_field")
        return field
    }

    // pixels turns a place given as 0 to 1000 across and down the whole display
    // into pixels.
    fun pixels(x: Int, y: Int): PointF {
        val size = displaySize()
        return PointF(x * size.width() / SPAN.toFloat(), y * size.height() / SPAN.toFloat())
    }

    // cursor shows the person where the screen tools act.
    val cursor by lazy { Cursor(this) }

    // tap touches a place in screen pixels, holding it for millis; a hold
    // shorter than a tap is a tap.
    fun tap(at: PointF, millis: Long = TAP_MS) {
        swipe(at, at, maxOf(millis, TAP_MS))
    }

    // swipe moves one finger in a straight line, in screen pixels.
    fun swipe(from: PointF, to: PointF, millis: Long = SWIPE_MS) {
        val gesture = GestureDescription.Builder().addStroke(stroke(from, to, millis)).build()
        perform(gesture, millis, listOf(from, to))
    }

    // pinch moves two fingers across a place, from close together to a quarter
    // of the screen apart for out, or the other way for in, kept on the screen.
    fun pinch(at: PointF, out: Boolean, millis: Long = SWIPE_MS) {
        val size = displaySize()
        val far = minOf(minOf(size.width(), size.height()) / 4f, at.x, size.width() - 1 - at.x)
        val start = if (out) PINCH_NEAR else far
        val end = if (out) far else PINCH_NEAR
        val left = PointF(at.x - start, at.y) to PointF(at.x - end, at.y)
        val right = PointF(at.x + start, at.y) to PointF(at.x + end, at.y)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke(left.first, left.second, millis))
            .addStroke(stroke(right.first, right.second, millis))
            .build()
        perform(gesture, millis, listOf(left.first, left.second, right.first, right.second))
    }

    // displaySize is the whole display in pixels, the space gestures are drawn in.
    private fun displaySize(): Rect =
        WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(this).bounds

    private fun stroke(from: PointF, to: PointF, millis: Long): StrokeDescription {
        val path = Path()
        path.moveTo(from.x, from.y)
        path.lineTo(to.x, to.y)
        return StrokeDescription(path, 0, millis)
    }

    // perform dispatches a gesture and waits for its fingers to lift. touching
    // are the places its fingers start and end.
    private fun perform(gesture: GestureDescription, millis: Long, touching: List<PointF>) {
        failIfPermissionPrompt(places = touching)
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
        if (!sent) throw failure("tools.gesture_not_sent")
        if (!done.get(millis + GESTURE_WAIT_MS, TimeUnit.MILLISECONDS)) {
            throw failure(
                "tools.gesture_cancelled"
            )
        }
    }

    companion object {
        private const val SPAN = 1_000
        private const val TAP_MS = 50L
        internal const val SWIPE_MS = 300L
        private const val PINCH_NEAR = 24f
        private const val SETTLE_STEP_MS = 120L
        private const val SETTLE_LIMIT_MS = 3_000L
        private const val STEADY_MS = 600L
        private const val WAIT_LIMIT_MS = 15_000L
        private const val APP_START_LIMIT_MS = 5_000L
        private const val GESTURE_WAIT_MS = 2_000L

        @Volatile private var service: ScreenService? = null

        val running get() = service != null

        // current is the service while it runs, for what works on a locked screen too.
        val current get() = service

        // ready returns the service once the screen is unlocked. The gate has
        // already checked that it's running.
        fun ready(): ScreenService {
            val service = checkNotNull(service)
            if (service.getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
                throw failure(
                    "tools.screen_locked"
                )
            }
            return service
        }
    }
}
