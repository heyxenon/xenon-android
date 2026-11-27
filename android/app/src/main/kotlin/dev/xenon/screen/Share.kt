package dev.xenon.screen

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import bind.Xenon
import dev.xenon.XenonApp
import dev.xenon.shared.R
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** ShareSwitch shares this phone's screen once the person lets Android capture it, through capture. */
@Composable
fun ShareSwitch(capture: () -> Unit) {
    val sharing = XenonApp.own.sharing
    val turn = { on: Boolean -> if (on) capture() else XenonApp.app.unshare() }
    ListItem(
        headlineContent = { Text(stringResource(R.string.share_screen)) },
        supportingContent = { Text(stringResource(R.string.share_screen_about)) },
        trailingContent = { Switch(sharing, null) },
        modifier = Modifier.toggleable(sharing, role = Role.Switch, onValueChange = turn),
    )
}

// What a shared screen is tuned by.
private const val BIT_RATE = 4_000_000
private const val FRAME_RATE = 30
private const val KEY_FRAME_SECONDS = 2 // at least this often, so a watcher that lost the picture gets it back
private const val REPEAT_AFTER_US = 100_000L // a still screen repeats its last frame, so a new watcher gets one
private const val LONGEST_PX = 1280f // enough to see by, light to send
private const val OUTPUT_WAIT_US = 100_000L // the encoder's wait for a frame: short, so stop is noticed soon
private const val SHOT_EVERY_MS = 340L // Android takes an Accessibility screenshot at most every 333 ms

/** captureIntent is Android's own question whether to let this app capture the screen. */
fun Context.captureIntent(): Intent {
    val projector = getSystemService(MediaProjectionManager::class.java)
    // Android 14 would let the person pick a single app; the others watch the whole screen.
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        projector.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
    } else {
        projector.createScreenCaptureIntent()
    }
}

/** Shared is this phone's screen while it is shared: from Android's capture (Share) or Presser's screenshots (Shots). */
interface Shared {
    fun encode(on: Boolean)
    fun keyFrame()
    fun stop()
    fun release()
}

// Share is this phone's screen while the person shares it. Android 14 lets a
// grant make one virtual display, so the display lasts the whole share, turns
// with the phone, and an encoder draws from it only while Go asks for frames.
class Share(private val context: Context, private val projection: MediaProjection, private val xenon: Xenon) : Shared {
    private val displays = context.getSystemService(DisplayManager::class.java)
    private var size = context.sharedSize()
    private val display = projection.createVirtualDisplay(
        "xenon", size.width, size.height, context.resources.displayMetrics.densityDpi,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, null,
    )!!
    private var encoder: Encoder? = null

    private val turned = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(id: Int) {
            if (id == Display.DEFAULT_DISPLAY) resize()
        }

        override fun onDisplayAdded(id: Int) = Unit

        override fun onDisplayRemoved(id: Int) = Unit
    }

    init {
        displays.registerDisplayListener(turned, null) // on this thread, the main one, where Go's asks come too
    }

    /** encode starts or stops encoding the screen, as Go asks while anyone watches. An encoder that can't start ends the share. */
    override fun encode(on: Boolean) {
        encoder?.stop()
        encoder = try {
            if (on) Encoder(display, size.width, size.height, xenon) else null
        } catch (e: Exception) {
            XenonApp.said = context.getString(R.string.share_failed)
            stop()
            null
        }
    }

    /** keyFrame makes the next frame a key frame, for a watcher that lost the picture. */
    override fun keyFrame() {
        encoder?.keyFrame()
    }

    /** stop has Android stop the projection, which then tells its callback. */
    override fun stop() = projection.stop()

    /** release lets go of the encoder and the display once the projection stopped. */
    override fun release() {
        displays.unregisterDisplayListener(turned)
        encode(false)
        display.release()
    }

    // resize fits the display to the screen once the phone turns, and starts
    // the encoder again at that size.
    private fun resize() {
        val now = context.sharedSize()
        if (now == size) return
        size = now
        display.resize(size.width, size.height, context.resources.displayMetrics.densityDpi)
        if (encoder != null) encode(true)
    }
}

// Encoder sends Go what display shows, or what is drawn on it without one, as
// H.264 in Annex B, from a thread of its own until stop.
private class Encoder(private val display: VirtualDisplay?, width: Int, height: Int, private val xenon: Xenon) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val input: Surface
    private val sending: Thread
    @Volatile private var on = true

    init {
        codec.configure(format(width, height), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        input = codec.createInputSurface()
        codec.start()
        display?.surface = input
        sending = thread {
            try {
                send()
            } catch (e: IllegalStateException) {
                // The codec broke, as when Android takes it for another app: the picture stops, not the app.
            }
            codec.release()
            input.release()
        }
    }

    // An encoder whose loop ended on a codec error is released, and asking it throws.
    fun keyFrame() {
        runCatching { codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }) }
        // A still screen stops giving frames after a few repeats, so the key
        // frame would wait for the next change: drawing the screen again gives one.
        display?.surface = null
        display?.surface = input
    }

    /** draw makes picture, scaled to fit, the next frame. */
    fun draw(picture: Bitmap) {
        val canvas = input.lockHardwareCanvas()
        canvas.drawBitmap(picture, null, Rect(0, 0, canvas.width, canvas.height), null)
        input.unlockCanvasAndPost(canvas)
    }

    // stop returns once the last frame went to Go, so the next encoder's
    // frames never cross this one's.
    fun stop() {
        display?.surface = null
        on = false
        sending.join()
    }

    // send hands Go each frame. The encoder gives SPS and PPS once, first, and
    // each key frame goes with them so a watcher can start from it.
    private fun send() {
        val info = MediaCodec.BufferInfo()
        var headers = ByteArray(0)
        while (on) {
            val index = codec.dequeueOutputBuffer(info, OUTPUT_WAIT_US)
            if (index < 0) continue
            val frame = ByteArray(info.size).also { codec.getOutputBuffer(index)!!.get(it) }
            codec.releaseOutputBuffer(index, false)
            when {
                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0 -> headers = frame
                info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0 -> share(headers + frame, info.presentationTimeUs)
                else -> share(frame, info.presentationTimeUs)
            }
        }
    }

    private fun share(frame: ByteArray, micros: Long) = xenon.shareFrame(frame, micros)
}

// format is H.264 as the network offers it to watchers (profile-level-id
// 42e01f): constrained baseline, each frame out as soon as it is in.
private fun format(width: Int, height: Int) = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
    setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileConstrainedBaseline)
    setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel31)
    setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
    setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEY_FRAME_SECONDS)
    setInteger(MediaFormat.KEY_PRIORITY, 0) // realtime
    setInteger(MediaFormat.KEY_LATENCY, 1)
    // A still screen gives no frames, and a new watcher's key frame would wait for the next change.
    setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, REPEAT_AFTER_US)
}

// sharedSize is the screen as it is turned now, scaled to be enough to see by
// and light to send.
private fun Context.sharedSize(): Size {
    val (width, height) = realSize()
    val scale = minOf(1f, LONGEST_PX / maxOf(width, height))
    return Size(aligned(width * scale), aligned(height * scale))
}

// aligned rounds a side to whole 16-pixel blocks, which encoders want.
private fun aligned(pixels: Float) = (pixels / 16).roundToInt() * 16

// Shots is this phone's screen from Presser's screenshots, for when Android's
// capture question can't be answered: Android takes one at most every 333 ms,
// so watchers see about 3 changes a second, through the same encoder.
@RequiresApi(Build.VERSION_CODES.R)
class Shots(private val presser: AccessibilityService, private val xenon: Xenon, private val stopped: () -> Unit) : Shared {
    private val main = Handler(Looper.getMainLooper())
    private var size = presser.sharedSize()
    private var encoder: Encoder? = null

    override fun encode(on: Boolean) {
        encoder?.stop()
        encoder = if (on) Encoder(null, size.width, size.height, xenon) else null
        encoder?.let(::shoot)
    }

    // The next shot, under SHOT_EVERY_MS away, comes out whole.
    override fun keyFrame() {
        encoder?.keyFrame()
    }

    override fun stop() = stopped()

    override fun release() = encode(false)

    // shoot draws a screenshot into encoder, and the next one SHOT_EVERY_MS after
    // this one began, until another encoder takes over or none is wanted.
    private fun shoot(into: Encoder) {
        if (encoder !== into) return
        val began = SystemClock.uptimeMillis()
        val next = Runnable { shoot(into) }
        presser.takeScreenshot(Display.DEFAULT_DISPLAY, presser.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
                shot.hardwareBuffer.use { buffer ->
                    if ((buffer.width > buffer.height) != (size.width > size.height)) { // the phone turned
                        size = presser.sharedSize()
                        return encode(true)
                    }
                    Bitmap.wrapHardwareBuffer(buffer, shot.colorSpace)?.let { if (encoder === into) runCatching { into.draw(it) } }
                }
                main.postAtTime(next, began + SHOT_EVERY_MS)
            }

            override fun onFailure(error: Int) {
                main.postAtTime(next, began + SHOT_EVERY_MS)
            }
        })
    }
}

/** realSize is the screen's width and height in pixels as it is turned now. */
fun Context.realSize(): Pair<Int, Int> {
    val real = Point().also { @Suppress("DEPRECATION") getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(it) }
    return real.x to real.y
}
