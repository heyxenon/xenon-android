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
import androidx.window.layout.WindowMetricsCalculator
import dev.xenon.access.Setting
import dev.xenon.accessibility.Presser
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

// ScreenAccess is what every screen tool needs: this service switched on.
val ScreenAccess = Setting(
    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
    "screen control",
    hint = "Turn on xenon in this phone's Accessibility settings. On a sideloaded build, Settings may block it until the person taps Allow restricted settings in xenon's App info.",
) { ScreenService.running }

// ScreenService serves the screen tools and remote control, so Accessibility settings list xenon once.
class ScreenService : AccessibilityService() {
    @Volatile private var latest: ScreenContent? = null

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
    fun read(): ScreenContent = readOrNull() ?: error("No window is in front that xenon can read.")

    // readOrNull is read, or null while no window is in front, as between two
    // windows.
    private fun readOrNull(): ScreenContent? {
        val root = frontRoot() ?: return null
        val content = ScreenContent.read(root, inFront(root))
        latest = content
        return content
    }

    // frontRoot is the root of the window in front. Android sometimes has no
    // active window to give, as while windows change, though the window list
    // still marks the one in front.
    private fun frontRoot(): AccessibilityNodeInfo? =
        rootInActiveWindow ?: windows.firstOrNull { it.isActive || it.isFocused }?.root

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

    // settled reads the screen until it has stayed the same for a moment, so
    // an action's result shows rather than the screen before it: a tap that
    // opens another app leaves the old screen up for a few hundred
    // milliseconds. An empty screen is most likely one window giving way to
    // the next, so it never counts as settled.
    fun settled(): ScreenContent {
        val until = SystemClock.uptimeMillis() + SETTLE_LIMIT_MS
        var shown: ScreenContent? = null
        var steadySince = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() < until) {
            // Between two windows there may be none to read, which is a change too.
            val again = readOrNull()
            if (again == null || again != shown || again.elements.isEmpty()) {
                shown = again
                steadySince = SystemClock.uptimeMillis()
            } else if (SystemClock.uptimeMillis() - steadySince >= STEADY_MS) {
                return again
            }
            Thread.sleep(SETTLE_STEP_MS)
        }
        return shown ?: read()
    }

    // waitFor reads the screen until an element's label holds the text.
    fun waitFor(text: String) {
        val until = SystemClock.uptimeMillis() + WAIT_LIMIT_MS
        while (!shows(text)) {
            if (SystemClock.uptimeMillis() > until) error("“$text” didn't appear within 15 seconds.")
            Thread.sleep(SETTLE_STEP_MS)
        }
    }

    // shows is whether an element's label holds the text. While no window can
    // be read, as between two windows, it doesn't yet.
    private fun shows(text: String): Boolean {
        val screen = readOrNull() ?: return false
        return screen.elements.values.any { it.label.contains(text, ignoreCase = true) }
    }

    // shown waits up to 5 seconds for the app to come to the front, then reads
    // the screen once it settles. Something else that stays in front, such as
    // the volume panel, fails it.
    fun shown(packageName: String, name: String): ScreenContent {
        val until = SystemClock.uptimeMillis() + APP_START_LIMIT_MS
        while (frontPackage() != packageName && SystemClock.uptimeMillis() < until) {
            Thread.sleep(SETTLE_STEP_MS)
        }
        val screen = settled()
        if (frontPackage() != packageName) error("“$name” didn't come to the front. Ask the person to tap it, then try again.")
        return screen
    }

    // element finds a ref or label on the latest screen.
    fun element(target: String): ScreenContent.Element {
        return (latest ?: ScreenContent("", emptyMap())).find(target)
    }

    // focusedField is the text field that has focus, for typing into it.
    fun focusedField(): AccessibilityNodeInfo {
        failIfPermissionPrompt()
        val field = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (field == null || !field.isEditable) error("No text field is focused. Tap one first.")
        return field
    }

    // pixels turns a place given as 0 to 1000 across and down the whole display
    // into pixels.
    fun pixels(x: Int, y: Int): PointF {
        val size = displaySize()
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
    private fun displaySize(): Rect = WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(this).bounds

    private fun stroke(from: PointF, to: PointF, millis: Long): StrokeDescription {
        val path = Path()
        path.moveTo(from.x, from.y)
        path.lineTo(to.x, to.y)
        return StrokeDescription(path, 0, millis)
    }

    // failIfPermissionPrompt fails where acting could give xenon more access
    // than the person gave it: Android's permission dialogs, and in Settings
    // whatever names xenon. Reading any of them is fine. element and places
    // are what the action touches.
    fun failIfPermissionPrompt(element: ScreenContent.Element? = null, places: List<PointF> = emptyList()) {
        val root = frontRoot() ?: error("No window is in front that xenon can read.")
        val prompt = when (root.packageName?.toString()) {
            in PERMISSION_PROMPTS -> true
            in SETTINGS_APPS -> namesXenon(root, element, places)
            else -> false
        }
        if (prompt) error("That's a permission prompt; the person has to answer it themselves.")
    }

    // namesXenon is whether a Settings window names xenon, in any case, where
    // it matters: in its title, in plain text such as a page's heading or a
    // dialog's question, or in what the action touches. A row of a list has
    // actions, so xenon's row there stops only taps on that row.
    private fun namesXenon(root: AccessibilityNodeInfo, element: ScreenContent.Element?, places: List<PointF>): Boolean {
        val xenon = appName(packageName)
        if (root.window?.title?.toString()?.contains(xenon, ignoreCase = true) == true) return true
        val elements = ScreenContent.read(root, "").elements.values
        // Elements come parents first, so the last that holds a place is innermost.
        val touched = listOfNotNull(element) + places.mapNotNull { place -> elements.lastOrNull { it.holds(place) } }
        return elements.any { it.actions.isEmpty() && it.label.contains(xenon, ignoreCase = true) } ||
            touched.any { it.label.contains(xenon, ignoreCase = true) }
    }

    private fun ScreenContent.Element.holds(place: PointF): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        return bounds.contains(place.x.toInt(), place.y.toInt())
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
        check(sent) { "The gesture couldn't be sent." }
        check(done.get(millis + GESTURE_WAIT_MS, TimeUnit.MILLISECONDS)) { "The gesture was cancelled." }
    }

    companion object {
        private const val SPAN = 1_000
        private const val TAP_MS = 50L
        private const val SWIPE_MS = 300L
        private const val PINCH_NEAR = 24f
        private const val SETTLE_STEP_MS = 120L
        private const val SETTLE_LIMIT_MS = 3_000L
        private const val STEADY_MS = 600L
        private const val WAIT_LIMIT_MS = 15_000L
        private const val APP_START_LIMIT_MS = 5_000L
        private const val GESTURE_WAIT_MS = 2_000L

        // The apps that ask the person for permissions: the permission
        // controller, the package installer before Android 10, and Xiaomi's own.
        private val PERMISSION_PROMPTS = setOf(
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.lbe.security.miui",
        )

        // The apps whose pages switch xenon's access on and off: Settings, and
        // Xiaomi's App info.
        private val SETTINGS_APPS = setOf("com.android.settings", "com.miui.securitycenter")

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
