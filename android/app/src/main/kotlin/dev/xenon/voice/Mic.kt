package dev.xenon.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Mic hands Go what the person says, 0.1 s at a time: 16 kHz mono float32
 * little-endian, heard through the phone's call echo cancelling, so the
 * person can cut in over xenon's voice.
 */
class Mic(private val hear: (ByteArray) -> Unit) {
    @Volatile private var reading: Thread? = null

    /** start opens the mic unless it is open; it throws when another app holds it. */
    @SuppressLint("MissingPermission") // asked for before talk turns on
    fun start() {
        if (reading != null) return
        val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT), READ * Float.SIZE_BYTES * 4)
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, size)
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("Another app is using the microphone.")
        }
        // Null where the phone has none.
        val effects = listOfNotNull(AcousticEchoCanceler.create(record.audioSessionId), NoiseSuppressor.create(record.audioSessionId))
        effects.forEach { it.enabled = true }
        record.startRecording()
        val reader = thread(start = false, name = "xenon-mic") {
            val sound = FloatArray(READ)
            while (reading === Thread.currentThread()) {
                val read = record.read(sound, 0, READ, AudioRecord.READ_BLOCKING)
                if (read <= 0) break
                val pcm = ByteArray(read * Float.SIZE_BYTES)
                ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().put(sound, 0, read)
                hear(pcm)
            }
            if (reading === Thread.currentThread()) reading = null
            record.stop()
            record.release()
            effects.forEach { it.release() }
        }
        reading = reader
        reader.start()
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
