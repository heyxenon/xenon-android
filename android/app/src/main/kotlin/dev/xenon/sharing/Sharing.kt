package dev.xenon.sharing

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
import android.util.Log
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.annotation.RequiresApi
import bind.Xenon
import dev.xenon.XenonApp
import dev.xenon.callAsync
import dev.xenon.shared.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

// What a shared screen is tuned by; Go picks the bitrate and the largest size watchers show.
private const val FRAME_RATE = 30

// at least this often, so a watcher that lost the picture gets it back
private const val KEY_FRAME_SECONDS = 2

// a still screen repeats its last frame, so a new watcher gets one
private const val REPEAT_AFTER_US = 100_000L
private val LONGEST_PX = listOf(2560, 1920, 1280, 960, 640)

// the encoder's wait for a frame: short, so stop is noticed soon
private const val OUTPUT_WAIT_US = 100_000L

// Android takes an Accessibility screenshot at most every 333 ms
private const val SHOT_EVERY_MS = 340L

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

/** Encoding is what Go asks the encoder for: bits a second, and the long side of the largest picture a watcher shows, or 0. */
data class Encoding(val bitrate: Int, val size: Int) {
    constructor(json: JSONObject) : this(json.getInt("bitrate"), json.optInt("size"))
}

/** Shared is this phone's screen while it is captured: from Android's capture (Share) or Presser's screenshots (Shots). */
interface Shared {
    /** encode starts the encoder, retunes it, or stops it with null. */
    fun encode(want: Encoding?)

    fun keyFrame()

    fun stop()

    fun release()
}

// Share is this phone's screen while the person shares it. Android 14 lets a
// grant make one virtual display, so the display lasts the whole share, turns
// with the phone, and an encoder draws from it only while Go asks for frames.
class Share(
    private val context: Context,
    private val projection: MediaProjection,
    private val xenon: Xenon,
    private var want: Encoding
) : Shared {
    private val displays = context.getSystemService(DisplayManager::class.java)
    private var size = context.sharedSize(want.size)
    private val display = projection.createVirtualDisplay(
        "xenon",
        size.width,
        size.height,
        context.resources.displayMetrics.densityDpi,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
        null,
        null,
        null
    )!!
    private var encoder: Encoder? = null

    private val turned = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(id: Int) {
            if (id == Display.DEFAULT_DISPLAY) turnedTo()
        }

        override fun onDisplayAdded(id: Int) = Unit

        override fun onDisplayRemoved(id: Int) = Unit
    }

    init {
        // on this thread, the main one, where Go's asks come too
        displays.registerDisplayListener(turned, null)
        encode(want)
    }

    // An encoder that can't start ends the capture.
    override fun encode(want: Encoding?) {
        if (want != null) this.want = want
        val running = encoder
        if (want != null && running != null &&
            context.sharedSize(want.size) == size
        ) {
            return running.retune(want.bitrate)
        }
        running?.stop()
        encoder = null
        if (want == null) return
        try {
            resize()
            encoder = Encoder(display, size.width, size.height, want.bitrate, xenon)
        } catch (e: Exception) {
            Log.w("xenon", "Sharing the screen failed", e)
            XenonApp.said = context.getString(R.string.share_failed)
            stop()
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
        encode(null)
        display.release()
    }

    // turnedTo starts the encoder again at the new size once the phone turns.
    private fun turnedTo() {
        if (context.sharedSize(want.size) != size && encoder != null) encode(want)
    }

    private fun resize() {
        val now = context.sharedSize(want.size)
        if (now == size) return
        size = now
        display.resize(size.width, size.height, context.resources.displayMetrics.densityDpi)
    }
}

// Encoder sends Go what display shows, or what is drawn on it without one, as
// H.264 in Annex B, from a thread of its own until stop.
private class Encoder(
    private val display: VirtualDisplay?,
    width: Int,
    height: Int,
    bitrate: Int,
    private val xenon: Xenon
) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val input: Surface
    private val sending: Job

    @Volatile private var on = true

    init {
        codec.configure(
            format(width, height, bitrate),
            null,
            null,
            MediaCodec.CONFIGURE_FLAG_ENCODE
        )
        input = codec.createInputSurface()
        codec.start()
        display?.surface = input
        sending = callAsync {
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
        runCatching {
            codec.setParameters(
                Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }
            )
        }
        // A still screen stops giving frames after a few repeats, so the key
        // frame would wait for the next change: drawing the screen again gives one.
        display?.surface = null
        display?.surface = input
    }

    fun retune(bitrate: Int) {
        runCatching {
            codec.setParameters(
                Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, bitrate) }
            )
        }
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
        runBlocking { sending.join() }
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

                info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0 -> share(
                    headers + frame,
                    info.presentationTimeUs
                )

                else -> share(frame, info.presentationTimeUs)
            }
        }
    }

    private fun share(frame: ByteArray, micros: Long) = xenon.shareFrame(frame, micros)
}

// format is H.264 as the network offers it to watchers (profile-level-id
// 42e01f): constrained baseline, each frame out as soon as it is in.
private fun format(width: Int, height: Int, bitrate: Int) =
    MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
        setInteger(
            MediaFormat.KEY_COLOR_FORMAT,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
        )
        setInteger(
            MediaFormat.KEY_PROFILE,
            MediaCodecInfo.CodecProfileLevel.AVCProfileConstrainedBaseline
        )
        setInteger(MediaFormat.KEY_LEVEL, MediaCodecInfo.CodecProfileLevel.AVCLevel31)
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, KEY_FRAME_SECONDS)
        setInteger(MediaFormat.KEY_PRIORITY, 0) // realtime
        setInteger(MediaFormat.KEY_LATENCY, 1)
        // A still screen gives no frames, and a new watcher's key frame would wait for the next change.
        setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, REPEAT_AFTER_US)
    }

// sharedSize is the screen as it is turned now, scaled to the largest step
// that fits both the screen and wanted, the largest picture a watcher shows.
private fun Context.sharedSize(wanted: Int): Size {
    val (width, height) = realSize()
    val longest = maxOf(width, height)
    val fits = if (wanted > 0) minOf(longest, wanted) else longest
    val step = LONGEST_PX.firstOrNull { it <= fits } ?: LONGEST_PX.last()
    val scale = minOf(1f, step.toFloat() / longest)
    return Size(aligned(width * scale), aligned(height * scale))
}

// aligned rounds a side to an even number of pixels, as H.264's colour is
// half size; rounding to 16 would bend the shape and leave black bands.
private fun aligned(pixels: Float) = (pixels / 2).roundToInt() * 2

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

/** realSize is the screen's width and height in pixels as it is turned now. */
fun Context.realSize(): Pair<Int, Int> {
    val real =
        Point().also {
            @Suppress("DEPRECATION")
            getSystemService(DisplayManager::class.java)
                .getDisplay(Display.DEFAULT_DISPLAY).getRealSize(
                    it
                )
        }
    return real.x to real.y
}
