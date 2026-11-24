package dev.xenon

import android.app.Activity
import android.content.Context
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
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import bind.Xenon
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** ShareSwitch shares this phone's screen once the person lets Android capture it. */
@Composable
fun ShareSwitch() {
    val context = LocalContext.current
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) XenonService.running?.share(result.data!!)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Share this screen", Modifier.weight(1f))
        Switch(XenonService.own.sharing, { on ->
            if (on) {
                val projector = context.getSystemService(MediaProjectionManager::class.java)
                // Android 14 would let the person pick a single app; the others watch the whole screen.
                asking.launch(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        projector.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                    } else {
                        projector.createScreenCaptureIntent()
                    },
                )
            } else {
                XenonService.running?.unshare()
            }
        })
    }
}

// Share is this phone's screen while the person shares it. Android 14 lets a
// grant make one virtual display, so the display lasts the whole share, turns
// with the phone, and an encoder draws from it only while Go asks for frames.
class Share(private val context: Context, private val projection: MediaProjection, private val xenon: Xenon) {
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
    fun encode(on: Boolean) {
        encoder?.stop()
        encoder = try {
            if (on) Encoder(display, size.width, size.height, xenon) else null
        } catch (e: Exception) {
            XenonService.said = "This phone couldn't send its screen, so sharing stopped."
            stop()
            null
        }
    }

    /** keyFrame makes the next frame a key frame, for a watcher that lost the picture. */
    fun keyFrame() {
        encoder?.keyFrame()
    }

    /** stop has Android stop the projection, which then tells its callback. */
    fun stop() = projection.stop()

    /** release lets go of the encoder and the display once the projection stopped. */
    fun release() {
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

// Encoder sends Go what display shows, as H.264 in Annex B, from a thread of
// its own until stop.
private class Encoder(private val display: VirtualDisplay, width: Int, height: Int, private val xenon: Xenon) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val input: Surface
    @Volatile private var on = true

    init {
        codec.configure(format(width, height), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        input = codec.createInputSurface()
        codec.start()
        display.surface = input
        thread {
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
        display.surface = null
        display.surface = input
    }

    fun stop() {
        display.surface = null
        on = false
    }

    // send hands Go each frame. The encoder gives SPS and PPS once, first, and
    // each key frame goes with them so a watcher can start from it.
    private fun send() {
        val info = MediaCodec.BufferInfo()
        var headers = ByteArray(0)
        while (on) {
            val index = codec.dequeueOutputBuffer(info, 100_000) // µs; short, so stop is noticed soon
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
    setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
    setInteger(MediaFormat.KEY_FRAME_RATE, 30)
    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
    setInteger(MediaFormat.KEY_PRIORITY, 0) // realtime
    setInteger(MediaFormat.KEY_LATENCY, 1)
    // A still screen gives no frames, and a new watcher's key frame would wait for the next change.
    setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000)
}

// sharedSize is the screen as it is turned now, scaled to be enough to see by
// and light to send.
private fun Context.sharedSize(): Size {
    val (width, height) = realSize()
    val scale = minOf(1f, 1280f / maxOf(width, height))
    return Size(aligned(width * scale), aligned(height * scale))
}

// aligned rounds a side to whole 16-pixel blocks, which encoders want.
private fun aligned(pixels: Float) = (pixels / 16).roundToInt() * 16
