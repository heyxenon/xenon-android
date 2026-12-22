package dev.xenon.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK
import android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.accessibilityservice.InputMethod.AccessibilityInputConnection
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.XenonApp
import dev.xenon.sharing.Shots
import dev.xenon.sharing.realSize
import dev.xenon.tools.screen.keys.typeInto
import kotlin.math.abs
import org.json.JSONObject

// Presser presses a controller's input on this phone: fingers and the mouse's
// left button as gestures, the wheel as a swipe, and text and a few keys in
// the focused field. It has no hover: a pointer that isn't down does nothing.
class Presser private constructor(private val service: AccessibilityService) {
    private class Finger(var id: Int, var x: Float, var y: Float) {
        var prev: StrokeDescription? = null
        var tx = x
        var ty = y
        var lifting = false
        var last = false
        var jitter = false
        var stroke: StrokeDescription? = null
        var endX = x
        var endY = y
    }

    private val main = Handler(Looper.getMainLooper())
    private val live = LinkedHashMap<Int, Finger>()
    private var busy = false
    private var dirty = false
    private var stale = 0
    private var at: Pair<Float, Float>? = null
    private var wheeling = false
    private var wheel = 0f

    /**
     * press presses one control Input, e.g. {"touch":{"finger":0,"x":0.5,"y":0.25,"down":true}}.
     * Call it from any thread: everything is pressed later on the main thread,
     * in the order it came.
     */
    fun press(input: String) {
        val o = JSONObject(input)
        o.optJSONObject("touch")?.let {
            finger(it.getInt("finger"), it.getDouble("x"), it.getDouble("y"), it.getBoolean("down"))
        }
        o.optJSONObject("mouse")?.let {
            // the left button
            finger(0, it.getDouble("x"), it.getDouble("y"), it.getInt("buttons") and 1 != 0)
            scrolled(it.getInt("wheel"))
        }
        o.optJSONObject("key")?.let {
            if (it.getBoolean("down")) main.post { key(it.getString("name")) }
        }
        if (o.has("text")) main.post { text(o.getString("text")) }
        if (o.optBoolean("release")) release()
    }

    // finger puts finger id at x, y: down starts its stroke or continues it, up ends it.
    private fun finger(id: Int, x: Double, y: Double, down: Boolean) {
        val (px, py) = place(x, y)
        main.post {
            at = px to py
            val held = live[id]
            when {
                !down -> held?.apply {
                    tx = px
                    ty = py
                    lifting = true
                }

                held != null && !held.lifting -> held.apply {
                    tx = px
                    ty = py
                }

                else -> {
                    live.remove(id)?.let { old ->
                        old.id = --stale
                        live[old.id] = old
                    }
                    live[id] = Finger(id, px, py)
                }
            }
            dirty = true
            if (!busy) {
                dirty = false
                pump()
            }
        }
    }

    private fun pump() {
        if (busy) return
        if (current !== this) return live.clear()
        if (live.isEmpty()) return
        val builder = GestureDescription.Builder()
        val stepping = ArrayList<Finger>(live.values)
        for (c in stepping) {
            var ex = c.tx
            val ey = c.ty
            if (ex == c.x && ey == c.y) {
                ex = c.x + if (c.jitter || c.x < 1f) 1f else -1f
                c.jitter = !c.jitter
            }
            val path = Path().apply {
                moveTo(c.x, c.y)
                lineTo(ex, ey)
            }
            val stroke =
                c.prev?.continueStroke(path, 0, SEG_MS, !c.lifting)
                    ?: StrokeDescription(path, 0, SEG_MS, !c.lifting)
            builder.addStroke(stroke)
            c.stroke = stroke
            c.last = c.lifting
            c.endX = ex
            c.endY = ey
        }
        busy = true
        dispatch(builder.build()) { done ->
            busy = false
            if (done) {
                for (c in stepping) {
                    c.prev = c.stroke
                    c.x = c.endX
                    c.y = c.endY
                    if (c.last && live[c.id] === c) live.remove(c.id)
                }
            } else {
                broke()
            }
            next()
        }
    }

    private fun dispatch(gesture: GestureDescription, done: (Boolean) -> Unit) {
        val settle = object : AccessibilityService.GestureResultCallback(), Runnable {
            var settled = false

            fun end(ok: Boolean) {
                if (settled) return
                settled = true
                main.removeCallbacks(this)
                done(ok)
            }

            override fun run() = end(false)

            override fun onCompleted(g: GestureDescription) = end(true)

            override fun onCancelled(g: GestureDescription) = end(false)
        }
        main.postDelayed(settle, STUCK_MS)
        if (!service.dispatchGesture(gesture, settle, main)) settle.end(false)
    }

    private fun broke() {
        live.values.removeAll { it.lifting }
        for (c in live.values) c.prev = null
    }

    private fun next() {
        if (live.isEmpty()) return scroll()
        if (dirty || live.values.any { it.lifting }) {
            dirty = false
            pump()
        } else {
            main.postDelayed({ if (!busy && live.isNotEmpty()) pump() }, HOLD_MS)
        }
    }

    /**
     * share taps Share in Android's question whether to share the screen, once
     * it shows, so a device asking to watch needs nobody here. Without it
     * after 5 s, it closes the question and shares from screenshots instead.
     */
    fun share() {
        val until = SystemClock.uptimeMillis() + ANSWER_MS
        val name = service.applicationInfo.loadLabel(service.packageManager).toString()
        main.post(object : Runnable {
            override fun run() {
                // Only the question that names xenon, so no other system dialog gets tapped.
                val button =
                    service.windows.mapNotNull { it.root }.filter {
                        it.packageName == "com.android.systemui" &&
                            it.findAccessibilityNodeInfosByText(name).isNotEmpty()
                    }
                        .firstNotNullOfOrNull {
                            it.findAccessibilityNodeInfosByViewId("android:id/button1")
                                .firstOrNull()
                        }
                val tapped = button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                if (!tapped && SystemClock.uptimeMillis() < until) main.postDelayed(this, 100)
                if (!tapped && SystemClock.uptimeMillis() >= until) shots()
            }
        })
    }

    // shots closes Android's question, if it still shows, and shares from
    // screenshots instead.
    private fun shots() {
        if (service.windows.any {
                it.isActive && it.root?.packageName == "com.android.systemui"
            }
        ) {
            service.performGlobalAction(GLOBAL_ACTION_BACK)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return XenonApp.app.refuse()
        XenonApp.app.shareFrom { xenon, want, stopped -> Shots(service, xenon, want, stopped) }
    }

    // release lifts every finger and drops the wheel: control ended.
    private fun release() = main.post {
        for (c in live.values) c.lifting = true
        wheel = 0f
        at = null
        if (!busy) pump()
    }

    private fun scrolled(pixels: Int) = main.post {
        wheel += pixels
        scroll()
    }

    private fun scroll() {
        if (wheeling || busy || live.isNotEmpty()) return
        val density = service.resources.displayMetrics.density
        val slop = WHEEL_SLOP_DP * density
        val want = wheel * density
        if (abs(want) < slop) return
        wheel = 0f
        val (width, height) = service.realSize()
        val reach = minOf(width, height).toFloat() / WHEEL_REACH
        val (ax, ay) = at ?: (width / 2f to height / 2f)
        val x = ax.coerceIn(reach, width - reach)
        val cy = ay.coerceIn(reach, height - reach)
        val ey = (cy + want.coerceIn(-reach, reach)).coerceIn(0f, height - 1f)
        if (abs(ey - cy) < slop) return
        val swipe =
            StrokeDescription(
                Path().apply {
                    moveTo(x, cy)
                    lineTo(x, ey)
                },
                0,
                WHEEL_MS,
                true
            )
        wheeling = true
        dispatch(GestureDescription.Builder().addStroke(swipe).build()) { done ->
            if (done) {
                val still =
                    swipe.continueStroke(
                        Path().apply {
                            moveTo(x, ey)
                            lineTo(x, ey)
                        },
                        0,
                        WHEEL_HOLD_MS,
                        false
                    )
                dispatch(GestureDescription.Builder().addStroke(still).build()) { held ->
                    wheeled(held)
                }
            } else {
                wheeled(done)
            }
        }
    }

    private fun wheeled(done: Boolean) {
        wheeling = false
        if (done) scroll()
    }

    private fun key(name: String) {
        when (name) {
            "back" -> service.performGlobalAction(GLOBAL_ACTION_BACK)

            "home" -> service.performGlobalAction(GLOBAL_ACTION_HOME)

            "enter" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                focusedField()?.performAction(
                    AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
                )
            }

            "backspace" -> erase()
        }
    }

    // text types as the screen tools do, unchecked: each key of a remote keyboard comes alone.
    // A field the node tree can't find, as a game's or a web view's, still has the keyboard's connection.
    private fun text(s: String) {
        val field = focusedField()
        if (field == null) {
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.TIRAMISU
            ) {
                typing()?.commitText(s, 1, null)
            }
            return
        }
        runCatching { service.typeInto(field, s, clear = false, check = false) }
    }

    private fun erase() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            typing()?.let { connection ->
                val time = SystemClock.uptimeMillis()
                for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                    connection.sendKeyEvent(
                        KeyEvent(time, time, action, KeyEvent.KEYCODE_DEL, 0)
                    )
                }
                return
            }
        }
        val field = focusedField() ?: return
        val now = shownText(field)
        val (start, end) = selection(field, now)
        val from = if (start <
            end
        ) {
            start
        } else if (end > 0) {
            now.offsetByCodePoints(end, -1)
        } else {
            return
        }
        edit(field, now.removeRange(from, end), from)
    }

    // typing is the keyboard's own connection to the focused field. It reaches
    // fields the accessibility tree can't edit, such as Compose's.
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun typing(): AccessibilityInputConnection? =
        service.inputMethod?.takeIf { it.currentInputStarted }?.currentInputConnection

    private fun focusedField() =
        service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }?.apply {
            refresh()
        }

    private fun shownText(field: AccessibilityNodeInfo) =
        field.text?.takeUnless { field.isShowingHintText }?.toString().orEmpty()

    // selection is the field's selection, or its end when it has none.
    private fun selection(field: AccessibilityNodeInfo, now: String): Pair<Int, Int> {
        val a = field.textSelectionStart
        val b = field.textSelectionEnd
        if (a !in 0..now.length || b !in 0..now.length) return now.length to now.length
        return minOf(a, b) to maxOf(a, b)
    }

    private fun edit(field: AccessibilityNodeInfo, value: String, cursor: Int) {
        val text =
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) return
        field.performAction(
            AccessibilityNodeInfo.ACTION_SET_SELECTION,
            Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
            }
        )
    }

    // place is x, y of 0..1 in pixels of the screen as it is turned now.
    private fun place(x: Double, y: Double): Pair<Float, Float> {
        val (width, height) = service.realSize()
        return (x * width).toFloat().coerceIn(0f, width - 1f) to
            (y * height).toFloat().coerceIn(0f, height - 1f)
    }

    companion object {
        /** current is null while xenon is off in Accessibility settings. */
        var current by mutableStateOf<Presser?>(null)
            private set

        fun on(service: AccessibilityService) {
            current = Presser(service)
            XenonApp.app.announce()
        }

        fun off() {
            current = null
            XenonApp.app.announce()
        }

        // to find Share screen in Android's question, then screenshots
        private const val ANSWER_MS = 5_000L
        private const val SEG_MS = 16L
        private const val HOLD_MS = 90L
        private const val WHEEL_MS = 250L
        private const val WHEEL_HOLD_MS = 120L
        private const val STUCK_MS = 1_000L
        private const val WHEEL_REACH = 3
        private const val WHEEL_SLOP_DP = 12f
    }
}
