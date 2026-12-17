package dev.xenon.watch

import android.content.Context
import android.content.pm.ServiceInfo
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.Running
import dev.xenon.said
import dev.xenon.shared.R
import dev.xenon.voice.Mic
import dev.xenon.voice.Mouth
import dev.xenon.voice.Speaker
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Talk is talking to the device that answers this watch's chats: the watch
 * sends that device its mic and plays the voice that comes back. It hears
 * and speaks nothing itself, so it needs no models.
 */
class Talk(
    private val context: Context,
    private val call: (String, String) -> String,
    hear: (ByteArray) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val mic = Mic(null, hear, {}) {}

    /** mouth says what the other device says: the watch's Speaker, or a test's Clock. */
    @Volatile var mouth: Mouth = Speaker(context, null)

    var talking by mutableStateOf(false)
        private set
    var speaking by mutableStateOf(false)
        private set

    /** line is why talking failed. */
    var line by mutableStateOf<String?>(null)
        private set

    /** talk starts or ends a talk in a new chat; the watch can't learn the owner's voice, so the other device answers anyone. */
    fun talk(on: Boolean) {
        line = null
        val hearing =
            JSONObject().put("wake", false)
                .put("cancelsEcho", AcousticEchoCanceler.isAvailable()).put(
                    "anyone",
                    true
                )
        val talk = JSONObject().put("chat", "").put("on", on)
        thread {
            val done = runCatching {
                call("hearing", hearing.toString())
                call("talk", talk.toString())
            }
            main.post { done.fold({ talked(on) }, { line = context.said(it.message.orEmpty()) }) }
        }
    }

    /** refused says the watch can't talk without the mic, which the person didn't allow. */
    fun refused() {
        line = context.getString(R.string.voice_no_mic)
    }

    /** event takes what Go says about the talk, on the main thread. */
    fun event(topic: String, body: JSONObject) {
        when (topic) {
            "talk" -> talked(body.getBoolean("on"))

            "speaking" -> speaking = body.getBoolean("on")

            "hearing" -> if (body.optString("state") ==
                "failed"
            ) {
                line = context.said(body.opt("why")?.toString().orEmpty())
            }
        }
    }

    // talked opens the mic while talking, held in Running so it keeps going as the watch's screen goes off.
    private fun talked(on: Boolean) {
        if (on == talking) return
        talking = on
        speaking = false
        mouth.inCall(on)
        val running = Running.current
        if (!on) {
            mic.stop()
            runCatching {
                running?.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, false)
            }
            return
        }
        runCatching {
            running?.foreground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE, true)
            mic.start(cancelsEcho = true)
        }.onFailure {
            talk(false)
            line = context.getString(R.string.voice_mic_busy)
        }
    }

    companion object {
        /** TOPICS are the events Talk takes; "speak" and "hush" go straight to the mouth, in Go's order. */
        val TOPICS = setOf("talk", "speaking", "hearing")
    }
}
