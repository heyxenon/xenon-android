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
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import dev.xenon.design.Heading
import dev.xenon.design.Look.Space
import dev.xenon.said
import dev.xenon.shared.R
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Voice is talking with xenon on this phone. Go hears and answers; this opens
 * the mic while the wake word, talking or teaching is on, holds it in the
 * service so it keeps hearing behind Home and locked, says what Go says, and
 * holds what the screens show of it.
 */
class Voice(private val context: Context, private val call: (String, String) -> String, hear: (ByteArray) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val saved = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val service = VoiceService(context)
    private val mic = Mic(hear) { main.post(::tellHearing) } // Go starts the wake word over after a silence
    private var speaking = false
    private var chat: String? = null // the chat on screen, which talking and a wake start in

    /** mouth says what Go says: the phone's Speaker, or a test's Clock. */
    @Volatile var mouth: Mouth = Speaker(context) { on -> main.post { speaking = on; listen() } }

    var wake by mutableStateOf(saved.getBoolean(WAKE, false))
        private set
    var onlyMine by mutableStateOf(saved.getBoolean(ONLY_MINE, true))
        private set
    var natural by mutableStateOf(saved.getBoolean(NATURAL, false))
        private set
    var talking by mutableStateOf(false)
        private set
    var teaching by mutableStateOf(false)
        private set

    /** talkingIn is a chat a wake or Go opened talking in, until the chat screen shows it. */
    var talkingIn by mutableStateOf<String?>(null)
        private set

    /** words is what the person is saying, as Go hears it. */
    var words by mutableStateOf("")
        private set

    /** line is how hearing gets ready, or why xenon can't hear. */
    var line by mutableStateOf<String?>(null)
        private set

    /** taught is how teaching xenon the person's voice goes. */
    var taught by mutableStateOf<String?>(null)
        private set

    /** joined shows talking off, as a new Go starts with it off, and tells it the wake word as the person left it. */
    fun joined() {
        talked(false)
        tellHearing()
        listen()
    }

    /** inChat is the chat on screen now, which talking and a wake start in from now on. */
    fun inChat(chat: String?) {
        if (chat == this.chat) return
        this.chat = chat
        if (wake) tellHearing()
    }

    fun shown() {
        talkingIn = null
    }

    fun wake(on: Boolean) {
        wake = on
        saved.edit().putBoolean(WAKE, on).apply()
        tellHearing()
        listen()
    }

    fun onlyMine(on: Boolean) {
        onlyMine = on
        saved.edit().putBoolean(ONLY_MINE, on).apply()
        tellHearing()
    }

    fun natural(on: Boolean) {
        natural = on
        saved.edit().putBoolean(NATURAL, on).apply()
        tellHearing()
    }

    fun talk(on: Boolean) = call("talk", JSONObject().put("chat", chat.orEmpty()).put("on", on), ::teachFirst) { talked(on) }

    /** teach starts teaching xenon the person's voice over, or stops, then saying after. */
    fun teach(on: Boolean, after: String? = null) = call("teach", JSONObject().put("on", on)) {
        teaching = on
        taught = if (on) context.getString(R.string.voice_teach_say) else after
        listen()
    }

    /** stopListening turns off all that listens, as the notice's Stop listening does. */
    fun stopListening() {
        if (wake) wake(false)
        if (talking) talk(false)
        if (teaching) teach(false)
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
            "woke", "talk" -> {
                body.optString("chat").ifEmpty { null }?.takeIf { it != chat }?.let { talkingIn = it }
                body.optString("why").ifEmpty { null }?.let { line = context.said(it) } // the turn heard didn't go
                talked(topic == "woke" || body.getBoolean("on"))
            }
            "taught" -> {
                body.opt("why")?.let { line = context.said(it.toString()) } // the take wasn't kept
                val read = body.opt("read")?.let { context.said(it.toString()) }
                val takes = body.getInt("takes")
                val of = body.getInt("of")
                when {
                    read != null -> taught = context.getString(R.string.voice_teach_read) + "\n" + read
                    takes < of -> taught = context.getString(R.string.voice_teach_again, takes, of)
                    else -> {
                        teach(false, context.getString(R.string.voice_taught))
                        if (wake) tellHearing() // the wake word waited for the person's voice
                    }
                }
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

    // tellHearing tells Go whether the wake word is on, the chat it talks in, whether the mic cancels echo,
    // whether anyone's voice is answered, and whether xenon speaks in the natural voice; each time, Go also starts the wake word over, as after the mic opens.
    private fun tellHearing() {
        val args = JSONObject().put("wake", wake).put("chat", chat.orEmpty()).put("cancelsEcho", AcousticEchoCanceler.isAvailable())
            .put("anyone", !onlyMine).put("natural", natural)
        call("hearing", args, ::teachFirst) {}
    }

    // teachFirst shows why Go refused; with only the person's voice answered, Go waits to wake or talk until it
    // knows their voice, so the wake switch or the mic button teaches it first, right there.
    private fun teachFirst(why: String) {
        when {
            TEACH_FIRST in why -> if (!teaching) teach(true)
            else -> line = context.said(why)
        }
    }

    /**
     * listen opens the mic while the wake word, talking or teaching is on,
     * through the call echo cancelling while talking, and closes it after.
     * The notice says how it listens. It runs again when xenon comes to the
     * front, as Android may only allow the mic from there.
     */
    fun listen() {
        if (!wake && !talking && !teaching) {
            mic.stop()
            service.release()
            return
        }
        if (!allowed(context)) {
            stopListening()
            return refused()
        }
        val says = when {
            speaking -> R.string.voice_speaking
            talking || teaching -> R.string.voice_listening
            else -> R.string.voice_listening_for_wake
        }
        if (!service.hold(says)) return
        runCatching { if (mic.start(cancelsEcho = talking)) tellHearing() }.onFailure {
            service.release()
            line = context.getString(R.string.voice_mic_busy)
        }
    }

    // call makes a call to Go off the main thread, then does done on the main thread, or failed with Go's why.
    private fun call(name: String, args: JSONObject, failed: (String) -> Unit = { line = context.said(it) }, done: () -> Unit) {
        thread {
            val error = runCatching { call(name, args.toString()) }.exceptionOrNull()
            main.post { if (error == null) done() else failed(error.message.orEmpty()) }
        }
    }

    companion object {
        /** TOPICS are the events Voice takes; "speak" and "hush" go straight to the mouth, in Go's order. */
        val TOPICS = setOf("hearing", "heard", "woke", "talk", "taught")
        private const val WAKE = "wake"
        private const val ONLY_MINE = "only_mine"
        private const val NATURAL = "natural"
        private const val TEACH_FIRST = "voice.teach_first"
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

/** VoiceSection is the Model page's Voice: the wake word, teaching xenon the person's voice, and the natural voice. */
@Composable
fun VoiceSection(voice: Voice) {
    val withMic = rememberMic(voice)
    Heading(stringResource(R.string.voice_title))
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_wake)) },
        supportingContent = voice.line?.let { { Text(it) } },
        trailingContent = { Switch(voice.wake, { withMic(it, voice::wake) }) },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_only_mine)) },
        trailingContent = { Switch(voice.onlyMine, voice::onlyMine) },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_teach)) },
        supportingContent = voice.taught?.let { { Text(it) } },
        trailingContent = { Switch(voice.teaching, { withMic(it, voice::teach) }) },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.voice_natural)) },
        trailingContent = { Switch(voice.natural, voice::natural) },
    )
}
