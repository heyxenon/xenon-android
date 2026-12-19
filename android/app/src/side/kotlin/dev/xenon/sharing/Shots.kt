package dev.xenon.sharing

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import androidx.annotation.RequiresApi
import bind.Xenon

// Android takes an Accessibility screenshot at most every 333 ms
private const val SHOT_EVERY_MS = 340L

// Shots is this phone's screen from Presser's screenshots, for when Android's
// capture question can't be answered: Android takes one at most every 333 ms,
// so watchers see about 3 changes a second, through the same encoder.
@RequiresApi(Build.VERSION_CODES.R)
class Shots(
    private val presser: AccessibilityService,
    private val xenon: Xenon,
    private var want: Encoding,
    private val stopped: () -> Unit
) : Shared {
    private val main = Handler(Looper.getMainLooper())
    private var size = presser.sharedSize(want.size)
    private var encoder: Encoder? = null

    init {
        encode(want)
    }

    override fun encode(want: Encoding?) {
        if (want != null) this.want = want
        val running = encoder
        if (want != null && running != null &&
            presser.sharedSize(want.size) == size
        ) {
            return running.retune(want.bitrate)
        }
        running?.stop()
        size = presser.sharedSize(this.want.size)
        encoder = want?.let { Encoder(null, size.width, size.height, it.bitrate, xenon) }
        encoder?.let(::shoot)
    }

    // The next shot, under SHOT_EVERY_MS away, comes out whole.
    override fun keyFrame() {
        encoder?.keyFrame()
    }

    override fun stop() = stopped()

    override fun release() = encode(null)

    // shoot draws a screenshot into encoder, and the next one SHOT_EVERY_MS after
    // this one began, until another encoder takes over or none is wanted.
    private fun shoot(into: Encoder) {
        if (encoder !== into) return
        val began = SystemClock.uptimeMillis()
        val next = Runnable { shoot(into) }
        presser.takeScreenshot(
            Display.DEFAULT_DISPLAY,
            presser.mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
                    shot.hardwareBuffer.use { buffer ->
                        if ((buffer.width > buffer.height) !=
                            (size.width > size.height)
                        ) {
                            return encode(want) // the phone turned
                        }
                        Bitmap.wrapHardwareBuffer(buffer, shot.colorSpace)?.let {
                            if (encoder === into) runCatching { into.draw(it) }
                        }
                    }
                    main.postAtTime(next, began + SHOT_EVERY_MS)
                }

                override fun onFailure(error: Int) {
                    main.postAtTime(next, began + SHOT_EVERY_MS)
                }
            }
        )
    }
}
