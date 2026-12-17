package dev.xenon.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.MILLISECONDS
import kotlin.concurrent.thread

/** Mouth says what Go says, in the order Go says it: the phone's Speaker, or for tests a Clock, which plays nothing. */
interface Mouth {
    /** speech queues the natural voice's next sound: 24 kHz mono float32 little-endian. */
    fun speech(pcm: ByteArray)

    /** say queues text for the device voice, until the natural voice is ready. */
    fun say(text: String)

    /** hush stops all that is said or waiting, at once. */
    fun hush()

    /** played is how far the person heard since the last hush: samples of sound and characters of text. */
    fun played(): Long

    /** inCall is on while talking: the phone is then in a call, so it cancels the echo of what xenon says. */
    fun inCall(on: Boolean) {}
}

/**
 * Speaker is the phone's Mouth: the natural voice's sound and the device
 * voice, one after the other. xenon speaks only while talking, so both go out
 * as a call does, and echo is told the natural voice's sound. Other sound is
 * lowered while it speaks.
 */
class Speaker(context: Context, private val echo: Echo?) : Mouth {
    private class Said(
        val cut: Int,
        val what: Any
    ) // what is sound or text; cut is the hushes before it came

    private val waiting = LinkedBlockingQueue<Said>()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = if (Build.VERSION.SDK_INT >=
        Build.VERSION_CODES.O
    ) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                CALL
            ).build()
    } else {
        null
    }
    private val writing = Any() // held while the track is written to or flushed

    @Volatile private var cut = 0 // hushes so far; what was said before the last one is dropped

    @Volatile private var track: AudioTrack? = null

    @Volatile private var heardFrom = 0L // the track's play head at the last hush

    @Volatile private var spoken = 0L // characters the device voice said since the last hush

    @Volatile private var saying = 0 // characters into what it says now
    private var ducked = false

    private val opening = lazy {
        // the device voice, once bound to the phone's speech engine
        val bound = CountDownLatch(1)
        TextToSpeech(context) { bound.countDown() }.apply {
            setOnUtteranceProgressListener(progress)
            setAudioAttributes(CALL)
            bound.await()
        }
    }
    private val deviceVoice by opening

    override fun speech(pcm: ByteArray) {
        val sound = FloatArray(pcm.size / Float.SIZE_BYTES)
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(sound)
        waiting.add(Said(cut, sound))
    }

    // Unless a headset is in, the call's sound goes to the loudspeaker, not the earpiece.
    override fun inCall(on: Boolean) {
        audio.mode = if (on) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (!on) return audio.clearCommunicationDevice()
        val devices = audio.availableCommunicationDevices
        if (devices.none {
                it.type in PRIVATE
            }
        ) {
            devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            }?.let(audio::setCommunicationDevice)
        }
    }

    override fun say(text: String) {
        waiting.add(Said(cut, text))
    }

    override fun hush() {
        cut++
        waiting.clear()
        if (opening.isInitialized()) deviceVoice.stop()
        synchronized(writing) {
            track?.let {
                it.pause()
                it.flush()
                heardFrom = head(it)
            }
        }
        spoken = 0
        saying = 0
    }

    override fun played(): Long =
        maxOf(0L, (track?.let(::head) ?: 0L) - heardFrom) + spoken + saying

    // play writes sound a slice at a time, so a hush stops it within one.
    private fun play(said: Said, sound: FloatArray) {
        var at = 0
        while (at < sound.size) {
            synchronized(writing) {
                if (said.cut != cut) return
                val out = track ?: newTrack().also { track = it }
                if (out.playState != AudioTrack.PLAYSTATE_PLAYING) out.play()
                val wrote =
                    out.write(sound, at, minOf(SLICE, sound.size - at), AudioTrack.WRITE_BLOCKING)
                if (wrote <= 0) return
                echo?.played(sound, at, wrote)
                at += wrote
            }
        }
    }

    private fun speak(said: Said, text: String) {
        val characters = text.codePointCount(0, text.length)
        if (deviceVoice.speak(text, TextToSpeech.QUEUE_ADD, null, "${said.cut} $characters") !=
            TextToSpeech.SUCCESS
        ) {
            spoken += characters // never said, so not waited for
        }
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(id: String) {}

        override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) {
            if (mine(id)) saying = start
        }

        override fun onDone(id: String) {
            if (!mine(id)) return
            spoken += id.substringAfter(' ').toLong()
            saying = 0
        }

        @Deprecated("The base class requires this one and routes the newer overload to it.")
        override fun onError(id: String) = onDone(id)

        private fun mine(id: String) = id.substringBefore(' ').toInt() == cut
    }

    private fun duck(on: Boolean) {
        if (on == ducked) return
        ducked = on
        // Android 7 has no focus requests; other sound just stays as loud there.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || focus == null) return
        if (on) audio.requestAudioFocus(focus) else audio.abandonAudioFocusRequest(focus)
    }

    init {
        thread(name = "xenon-speaker", isDaemon = true) {
            while (true) {
                // Quiet, it sleeps until there is something to say; speaking, it is quiet again once nothing came for a while.
                val said = if (ducked) waiting.poll(IDLE_MS, MILLISECONDS) else waiting.take()
                if (said == null) {
                    if (!(opening.isInitialized() && deviceVoice.isSpeaking)) duck(false)
                    continue
                }
                if (said.cut != cut) continue
                duck(true)
                when (val what = said.what) {
                    is FloatArray -> play(said, what)
                    is String -> speak(said, what)
                }
            }
        }
    }

    companion object {
        /** RATE is the natural voice's samples a second. */
        const val RATE = 24_000
        private const val SLICE = RATE / 50
        private const val IDLE_MS = 200L
        private val PRIVATE = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET
        )
    }
}

private val CALL = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

private fun newTrack() = AudioTrack.Builder()
    .setAudioAttributes(CALL)
    .setAudioFormat(
        AudioFormat.Builder().setSampleRate(Speaker.RATE).setEncoding(
            AudioFormat.ENCODING_PCM_FLOAT
        ).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
    )
    .setTransferMode(AudioTrack.MODE_STREAM)
    .build()

private fun head(track: AudioTrack) = track.playbackHeadPosition.toUInt().toLong()
