package dev.xenon.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.xenon.design.Look.Space
import dev.xenon.said
import dev.xenon.shared.R
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Voice is talking with xenon on this phone. Go hears and answers; this opens
 * the mic while talking is on, says what Go says, and holds what the screens
 * show of it.
 */
class Voice(private val context: Context, private val call: (String, String) -> String, hear: (ByteArray) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val mic = Mic(hear)
    private var chat: String? = null // the chat on screen, which talking starts in

    /** mouth says what Go says: the phone's Speaker, or a test's Clock. */
    @Volatile var mouth: Mouth = Speaker(context)

    var talking by mutableStateOf(false)
        private set

    /** talkingIn is a chat Go opened talking in, until the chat screen shows it. */
    var talkingIn by mutableStateOf<String?>(null)
        private set

    /** words is what the person is saying, as Go hears it. */
    var words by mutableStateOf("")
        private set

    /** line is how hearing gets ready, or why xenon can't hear. */
    var line by mutableStateOf<String?>(null)
        private set

    /** joined shows talking off, as a new Go starts with it off, and tells it whether the mic cancels echo. */
    fun joined() {
        talked(false)
        call("hearing", JSONObject().put("cancelsEcho", AcousticEchoCanceler.isAvailable())) {}
    }

    /** inChat is the chat on screen now, which talking starts in from now on. */
    fun inChat(chat: String?) {
        this.chat = chat
    }

    fun shown() {
        talkingIn = null
    }

    fun talk(on: Boolean) = call("talk", JSONObject().put("chat", chat.orEmpty()).put("on", on)) { talked(on) }

    /** stopListening turns off all that listens. */
    fun stopListening() {
        if (talking) talk(false)
    }

    /** refused says xenon can't hear without the mic, which the person didn't allow. */
    fun refused() {
        line = context.getString(R.string.voice_no_mic)
    }

    /** event takes what Go says about voice, on the main thread. */
    fun event(topic: String, body: JSONObject) {
        when (topic) {
            "hearing" -> line = when (body.getString("state")) {
                "getting_ready" -> context.getString(R.string.voice_getting_ready, body.getInt("percent"))
                "failed" -> context.said(body.get("why").toString())
                else -> null
            }
            "heard" -> words = body.getString("words")
            "talk" -> {
                body.optString("chat").ifEmpty { null }?.takeIf { it != chat }?.let { talkingIn = it }
                body.optString("why").ifEmpty { null }?.let { line = context.said(it) } // the turn heard didn't go
                talked(body.getBoolean("on"))
            }
        }
    }

    // talked shows talking on or off, whoever turned it.
    private fun talked(on: Boolean) {
        if (on == talking) return
        talking = on
        words = ""
        mouth.inCall(on)
        listen()
    }

    /** listen opens the mic while talking, and closes it after. */
    fun listen() {
        if (!talking) {
            mic.stop()
            return
        }
        if (!allowed(context)) {
            stopListening()
            return refused()
        }
        runCatching { mic.start() }.onFailure {
            line = context.getString(R.string.voice_mic_busy)
        }
    }

    // call makes a call to Go off the main thread, then does done on the main thread, or shows Go's why.
    private fun call(name: String, args: JSONObject, done: () -> Unit) {
        thread {
            val error = runCatching { call(name, args.toString()) }.exceptionOrNull()
            main.post { if (error == null) done() else line = context.said(error.message.orEmpty()) }
        }
    }

    companion object {
        /** TOPICS are the events Voice takes; "speak" and "hush" go straight to the mouth, in Go's order. */
        val TOPICS = setOf("hearing", "heard", "talk")
    }
}

private fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/** rememberMic turns something that listens off, or on once the person allows the mic, asking them first if need be. */
@Composable
fun rememberMic(voice: Voice): (Boolean, (Boolean) -> Unit) -> Unit {
    val context = LocalContext.current
    var then by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) then?.invoke(true) else voice.refused()
        then = null
    }
    return { on, turn ->
        if (!on || allowed(context)) {
            turn(on)
        } else {
            then = turn
            asking.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/** MicButton is the composer's mic: it talks with xenon in the chat, and stops. */
@Composable
fun MicButton(voice: Voice) {
    val withMic = rememberMic(voice)
    val label = stringResource(if (voice.talking) R.string.voice_stop_talking else R.string.voice_talk)
    FilledIconToggleButton(voice.talking, { withMic(it, voice::talk) }) {
        Icon(painterResource(R.drawable.icon_mic), label, Modifier.size(20.dp))
    }
}

/** HeardLine, above the composer, is what the person says as xenon hears it, or how hearing is. */
@Composable
fun HeardLine(voice: Voice) {
    val said = voice.line ?: voice.words.ifEmpty { null } ?: if (voice.talking) stringResource(R.string.voice_listening) else return
    Text(
        said,
        Modifier.padding(horizontal = Space.l, vertical = Space.xs).semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
