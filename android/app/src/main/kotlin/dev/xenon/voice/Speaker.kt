package dev.xenon.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.MILLISECONDS
import kotlin.concurrent.thread

/** Mouth says what Go says, in the order Go says it: the phone's Speaker, or for tests a Clock, which plays nothing. */
interface Mouth {
    /** say queues text for the device voice. */
    fun say(text: String)

    /** hush stops all that is said or waiting, at once. */
    fun hush()

    /** played is how far the person heard since the last hush, in characters. */
    fun played(): Long
}

/**
 * Speaker is the phone's Mouth: the phone's own speech engine, one piece
 * after the other. Other sound is lowered while it speaks.
 */
class Speaker(context: Context) : Mouth {
    private class Said(val cut: Int, val text: String) // cut is the hushes before it came

    private val waiting = LinkedBlockingQueue<Said>()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(SPEECH).build()
    @Volatile private var cut = 0 // hushes so far; what was said before the last one is dropped
    @Volatile private var spoken = 0L // characters said since the last hush
    @Volatile private var saying = 0 // characters into what it says now
    private var ducked = false

    private val opening = lazy { // bound to the phone's speech engine on first use
        val bound = CountDownLatch(1)
        TextToSpeech(context) { bound.countDown() }.apply {
            setOnUtteranceProgressListener(progress)
            setAudioAttributes(SPEECH)
            bound.await()
        }
    }
    private val deviceVoice by opening

    override fun say(text: String) {
        waiting.add(Said(cut, text))
    }

    override fun hush() {
        cut++
        waiting.clear()
        if (opening.isInitialized()) deviceVoice.stop()
        spoken = 0
        saying = 0
    }

    override fun played(): Long = spoken + saying

    private fun speak(said: Said) {
        val characters = said.text.codePointCount(0, said.text.length)
        if (deviceVoice.speak(said.text, TextToSpeech.QUEUE_ADD, null, "${said.cut} $characters") != TextToSpeech.SUCCESS) {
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
        if (on) audio.requestAudioFocus(focus) else audio.abandonAudioFocusRequest(focus)
    }

    init {
        thread(name = "xenon-speaker", isDaemon = true) {
            while (true) {
                // Quiet, it sleeps until there is something to say; speaking, it is quiet again once nothing came for a while.
                val said = if (ducked) waiting.poll(IDLE_MS, MILLISECONDS) else waiting.take()
                if (said == null) {
                    if (!deviceVoice.isSpeaking) duck(false)
                    continue
                }
                if (said.cut != cut) continue
                duck(true)
                speak(said)
            }
        }
    }

    private companion object {
        const val IDLE_MS = 200L
    }
}

private val SPEECH = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ASSISTANT)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()
