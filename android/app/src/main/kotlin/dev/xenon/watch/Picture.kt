package dev.xenon.watch

import android.app.Activity
import android.app.PictureInPictureParams
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Rational
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import dev.xenon.XenonApp
import dev.xenon.devices.Call
import dev.xenon.sharing.realSize
import java.nio.ByteBuffer
import org.json.JSONObject

// Player shows a watched screen's frames on surface as they come: H.264 in
// Annex B as Go gives them, each unit after a 4-byte start code. It starts at
// the first key frame, whose SPS and PPS set up the decoder, and shows each
// frame as soon as it is decoded. All its work runs on one thread.
class Player(private val surface: Surface) {
    /** size is the picture's width and height, once the first frame is decoded. */
    var size by mutableStateOf<IntSize?>(null)
        private set

    private val thread = object : HandlerThread("xenon-watch") {
        // A decoder that broke, as when Android takes it for another app, throws
        // here: the picture stops, not the app, and Back ends the watch.
        override fun run() {
            try {
                super.run()
            } catch (e: IllegalStateException) {
                codec?.release()
            }
        }
    }.apply { start() }
    private val handler = Handler(thread.looper)
    private var codec: MediaCodec? = null
    private val free = ArrayDeque<Int>() // the decoder's empty input buffers
    private val waiting = ArrayDeque<ByteArray>() // frames for them

    /** play shows frame, or drops it while waiting for the first key frame. Call it from any thread. */
    fun play(frame: ByteArray) {
        handler.post {
            if (codec == null) codec = decoder(frame) ?: return@post
            waiting.addLast(frame)
            codec?.let(::feed)
        }
    }

    /** release ends the decoder and returns once it no longer draws; frames played after it are dropped. The surface stays the caller's. */
    fun release() {
        handler.post {
            codec?.stop()
            codec?.release()
            thread.quit() // and drop the frames still waiting
        }
        thread.join()
    }

    private fun feed(codec: MediaCodec) {
        while (free.isNotEmpty() && waiting.isNotEmpty()) {
            val index = free.removeFirst()
            val frame = waiting.removeFirst()
            codec.getInputBuffer(index)!!.put(frame)
            // Decoders expect each frame's time after the last one's; when it is fed is near enough.
            codec.queueInputBuffer(index, 0, frame.size, System.nanoTime() / 1000, 0)
        }
    }

    // decoder is a decoder set up from key's SPS and PPS, or null when key is
    // no key frame.
    private fun decoder(key: ByteArray): MediaCodec? {
        val units = units(key)
        val sps = units.find { it.type == 7 } ?: return null
        val pps = units.find { it.type == 8 } ?: return null
        // Any size a decoder takes: it reads the real one from the SPS.
        val format =
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1920, 1080).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(START + sps))
                setByteBuffer("csd-1", ByteBuffer.wrap(START + pps))
                setInteger(MediaFormat.KEY_PRIORITY, 0) // realtime
                // Android 11 and later; earlier ones ignore it
                setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            }
        val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        codec.setCallback(
            object : MediaCodec.Callback() {
                override fun onInputBufferAvailable(codec: MediaCodec, index: Int) {
                    free.addLast(index)
                    feed(codec)
                }

                override fun onOutputBufferAvailable(
                    codec: MediaCodec,
                    index: Int,
                    info: MediaCodec.BufferInfo
                ) = codec.releaseOutputBuffer(index, true)

                override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                    size = if (format.containsKey(MediaFormat.KEY_CROP_RIGHT)) {
                        IntSize(
                            format.getInteger(MediaFormat.KEY_CROP_RIGHT) -
                                format.getInteger(MediaFormat.KEY_CROP_LEFT) +
                                1,
                            format.getInteger(MediaFormat.KEY_CROP_BOTTOM) -
                                format.getInteger(MediaFormat.KEY_CROP_TOP) +
                                1
                        )
                    } else {
                        IntSize(
                            format.getInteger(MediaFormat.KEY_WIDTH),
                            format.getInteger(MediaFormat.KEY_HEIGHT)
                        )
                    }
                }

                override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) =
                    Unit // the picture stops; Back ends the watch
            },
            handler
        )
        codec.configure(format, surface, null, 0)
        codec.start()
        return codec
    }
}

private val START = byteArrayOf(0, 0, 0, 1)

// units are frame's NAL units, each without its start code.
private fun units(frame: ByteArray): List<ByteArray> {
    val starts = (0..frame.size - 4).filter { at -> (0..3).all { frame[at + it] == START[it] } }
    return starts.mapIndexed { i, at ->
        frame.copyOfRange(at + 4, starts.getOrElse(i + 1) { frame.size })
    }
}

private val ByteArray.type get() = this[0].toInt() and 0x1F

/** Picture watches device's screen and shows it, fit inside modifier's space; while this phone controls it, a finger on it presses there. */
@Composable
fun Picture(device: String, controlling: Boolean, call: Call, modifier: Modifier) {
    var player by remember { mutableStateOf<Player?>(null) }
    val size = player?.size
    val fit = if (size !=
        null
    ) {
        Modifier.aspectRatio(size.width.toFloat() / size.height)
    } else {
        Modifier.fillMaxSize()
    }
    val activity = LocalActivity.current
    DisposableEffect(size) {
        activity?.corner(size, true)
        onDispose { activity?.corner(size, false) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // A TextureView, as a SurfaceView on Android 14 kept its first size when
        // the box took the picture's shape, and showed it stretched.
        AndroidView({ context ->
            TextureView(context).apply {
                // the screen going dark would take the surface, and the picture with it
                keepScreenOn = true
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var surface: Surface? = null

                    override fun onSurfaceTextureAvailable(
                        texture: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        surface =
                            Surface(texture).also {
                                player = Player(it).also { p -> XenonApp.player = p }
                            }
                        // A new surface starts from a key frame, and a new watch asks for one;
                        // a watch Go opened for a tool already does.
                        if (XenonApp.openedByTool == device) {
                            XenonApp.openedByTool = null
                        } else {
                            call(
                                "watch",
                                JSONObject().put("device", device).put(
                                    "size",
                                    context.realSize().let { maxOf(it.first, it.second) }
                                )
                            ) {}
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(
                        texture: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        XenonApp.player = null
                        player?.release()
                        surface?.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        }, if (controlling) fit.touches() else fit)
    }
}

// corner sets how the picture goes small over other apps once the person
// leaves this one: in its shape, and on its own from Android 12 while on.
private fun Activity.corner(size: IntSize?, on: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val params = PictureInPictureParams.Builder()
    // Android takes shapes from 1:2.39 to 2.39:1.
    if (size !=
        null
    ) {
        params.setAspectRatio(
            Rational(
                size.width,
                size.height.coerceIn(size.width * 100 / 239, size.width * 239 / 100)
            )
        )
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.setAutoEnterEnabled(on)
    setPictureInPictureParams(params.build())
}

// Moves go at most 10 a second: a buddy takes 80 ms to move an iPhone's
// pointer, and Go ends control once 64 inputs wait.
private const val MOVE_EVERY_MS = 100L

/**
 * touches presses where a finger is on this, 0..1 across and down, on the
 * device this phone controls: at once when it lands or lifts, else at most
 * every MOVE_EVERY_MS. It takes one finger, as a buddy presses only the first.
 */
fun Modifier.touches() = pointerInput(Unit) {
    var movedAt = 0L
    awaitPointerEventScope {
        while (true) {
            val finger = awaitPointerEvent().changes.first()
            if (finger.pressed == finger.previousPressed &&
                finger.uptimeMillis - movedAt < MOVE_EVERY_MS
            ) {
                continue
            }
            movedAt = finger.uptimeMillis
            val x = (finger.position.x / size.width).coerceIn(0f, 1f)
            val y = (finger.position.y / size.height).coerceIn(0f, 1f)
            XenonApp.app.send(
                JSONObject().put(
                    "touch",
                    JSONObject().put("finger", 0).put("x", x).put("y", y).put(
                        "down",
                        finger.pressed
                    )
                )
            )
        }
    }
}
