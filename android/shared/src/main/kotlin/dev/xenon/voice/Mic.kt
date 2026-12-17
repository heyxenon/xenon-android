package dev.xenon.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Mic hands Go what the person says, 0.1 s at a time: 16 kHz mono float32
 * little-endian. While waiting for "Hey xenon" it hears as speech recognition
 * does, untouched, which the wake word needs; while talking, through the
 * phone's call echo cancelling and xenon's own (Echo), so the person can
 * cut in over xenon's voice.
 * While Android silences it, for a call or another app's recording, nothing
 * is sent, not silence, and resumed runs once the sound comes back. loud
 * says how loud each piece is, for the screen.
 */
class Mic(
    private val echo: Echo?,
    private val hear: (ByteArray) -> Unit,
    private val loud: (Float) -> Unit,
    private val resumed: () -> Unit
) {
    @Volatile private var reading: Thread? = null
    private var cancelling = false

    /**
     * start opens the mic, or opens it again to start or stop cancelling
     * echo, and says whether it did; it throws when another app holds it.
     */
    @SuppressLint("MissingPermission") // asked for before wake, talk or teaching turns on
    fun start(cancelsEcho: Boolean): Boolean {
        if (reading != null && cancelsEcho == cancelling) return false
        stop()
        cancelling = cancelsEcho
        val source =
            if (cancelsEcho) {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.VOICE_RECOGNITION
            }
        val size =
            maxOf(
                AudioRecord.getMinBufferSize(
                    RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_FLOAT
                ),
                READ * Float.SIZE_BYTES * 4
            )
        val record =
            AudioRecord(
                source,
                RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_FLOAT,
                size
            )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("Another app is using the microphone.")
        }
        // Null where the phone has none.
        val effects = if (cancelsEcho) {
            listOfNotNull(
                AcousticEchoCanceler.create(record.audioSessionId),
                NoiseSuppressor.create(record.audioSessionId)
            )
        } else {
            emptyList()
        }
        effects.forEach { it.enabled = true }
        record.startRecording()
        val reader = thread(start = false, name = "xenon-mic") {
            val sound = FloatArray(READ)
            val silence = Silence(resumed)
            var reads = 0
            var silenced = false
            while (reading === Thread.currentThread()) {
                val read = record.read(sound, 0, READ, AudioRecord.READ_BLOCKING)
                if (read <= 0) break
                // Asked once a second.
                if (reads++ % (RATE / READ) ==
                    0
                ) {
                    silenced =
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        record.activeRecordingConfiguration?.isClientSilenced == true
                }
                if (!silence.passes(silenced)) continue
                if (cancelsEcho) echo?.heard(sound, read)
                val pcm = ByteArray(read * Float.SIZE_BYTES)
                ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().put(
                    sound,
                    0,
                    read
                )
                hear(pcm)
                loud(rms(sound, read))
            }
            if (reading === Thread.currentThread()) reading = null
            record.stop()
            record.release()
            effects.forEach { it.release() }
        }
        reading = reader
        reader.start()
        return true
    }

    fun stop() {
        val was = reading ?: return
        reading = null
        was.join(STOPPING_MS)
    }

    companion object {
        const val RATE = 16_000
        private const val READ = RATE / 10
        private const val STOPPING_MS = 500L
    }
}

/** rms is how loud the first n samples are: their root mean square. */
private fun rms(sound: FloatArray, n: Int) =
    sqrt((0 until n).sumOf { sound[it].toDouble() * sound[it] } / n).toFloat()

/** Silence lets sound through unless it is silenced, and runs resumed once each time the silencing ends. */
class Silence(private val resumed: () -> Unit) {
    private var was = false

    fun passes(silenced: Boolean): Boolean {
        if (was && !silenced) resumed()
        was = silenced
        return !silenced
    }
}

/** allowed says whether the person let xenon use the mic. */
fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
    PackageManager.PERMISSION_GRANTED
