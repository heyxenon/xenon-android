package dev.xenon.voice

import android.content.Context
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
class Voice(
    private val context: Context,
    private val call: (String, String) -> String,
    hear: (ByteArray) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val saved = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val service = VoiceService(context)

    // one for the mic and the speaker: it cancels what one plays from what the other hears
    private val echo = Echo.open()
    private val mic =
        Mic(echo, hear, { loud ->
            main.post {
                level = loud
            }
        }) { main.post(::tellHearing) } // Go starts the wake word over after a silence
    private var chat: String? = null // the chat on screen, which talking and a wake start in

    /** mouth says what Go says: the phone's Speaker, or a test's Clock. */
    @Volatile var mouth: Mouth = Speaker(context, echo)

    var wake by mutableStateOf(saved.getBoolean(WAKE, false))
        private set
    var onlyMine by mutableStateOf(saved.getBoolean(ONLY_MINE, true))
        private set
    var natural by mutableStateOf(saved.getBoolean(NATURAL, false))
        private set
    var talking by mutableStateOf(false)
        private set

    /** speaking is on while the person hears xenon, or will, as Go says. */
    var speaking by mutableStateOf(false)
        private set

    /** knowsYou is whether xenon knows the person's voice, as Go says. */
    var knowsYou by mutableStateOf(false)
        private set

    /** lesson is teaching xenon the person's voice, while its page shows. */
    var lesson by mutableStateOf<Lesson?>(null)
        private set

    /** talkingIn is a chat a wake or Go opened talking in, until the chat screen shows it. */
    var talkingIn by mutableStateOf<String?>(null)
        private set

    /** words is what the person is saying, as Go hears it. */
    var words by mutableStateOf("")
        private set

    /** notYou is on once a turn wasn't the person's voice, until xenon hears more. */
    var notYou by mutableStateOf(false)
        private set

    /** level is how loud the mic hears, its root mean square. */
    var level by mutableFloatStateOf(0f)
        private set

    /** percent is how far hearing is in getting ready, while it is. */
    var percent by mutableStateOf<Int?>(null)
        private set

    /** line is why xenon can't hear. */
    var line by mutableStateOf<String?>(null)
        private set

    /** noNatural is why the natural voice doesn't speak, under its switch. */
    var noNatural by mutableStateOf<String?>(null)
        private set

    private val teaching get() = lesson?.stage == Lesson.Stage.Taking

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
        turnWake(on)
        tellHearing()
    }

    fun onlyMine(on: Boolean) {
        onlyMine = on
        saved.edit().putBoolean(ONLY_MINE, on).apply()
        tellHearing()
    }

    fun natural(on: Boolean) {
        natural = on
        noNatural = null
        saved.edit().putBoolean(NATURAL, on).apply()
        tellHearing()
    }

    fun talk(on: Boolean) {
        line = null
        call("talk", JSONObject().put("chat", chat.orEmpty()).put("on", on), ::teachFirst) {
            talked(on)
        }
    }

    /** learn shows the teaching page; wakeAfter turns the wake word on once it is done. */
    fun learn(wakeAfter: Boolean = false) {
        lesson = Lesson(wakeAfter)
    }

    /** startLesson starts teaching from the start, on the page learn showed. */
    fun startLesson() = call("teach", JSONObject().put("on", true)) { answer ->
        lesson?.started(JSONObject(answer).getInt("of"))
        listen()
    }

    /** closeLesson stops teaching, if it's on, and closes its page. */
    fun closeLesson() {
        if (teaching) call("teach", JSONObject().put("on", false)) {}
        lesson = null
        listen()
    }

    /** stopListening turns off all that listens, as the notice's Stop listening does. */
    fun stopListening() {
        if (wake) wake(false)
        if (talking) talk(false)
        if (lesson != null) closeLesson()
    }

    /** refused says xenon can't hear without the mic, which the person didn't allow. */
    fun refused() {
        line = context.getString(R.string.voice_no_mic)
    }

    /** event takes what Go says about voice, on the main thread. */
    fun event(topic: String, body: JSONObject) {
        when (topic) {
            "hearing" -> hearing(body)

            "heard" -> {
                words = body.getString("words")
                if (words.isBlank()) return
                notYou = false
                line = null // it hears again
            }

            "not_owner" -> notYou = true

            "woke", "talk" -> {
                body.optString("chat").ifEmpty { null }?.takeIf { it != chat }?.let {
                    talkingIn = it
                }
                talked(topic == "woke" || body.getBoolean("on"))
                // the turn heard didn't go
                body.optString("why").ifEmpty { null }?.let { line = context.said(it) }
            }

            "speaking" -> {
                speaking = body.getBoolean("on")
                listen()
            }

            "owner" -> owner(body)

            "taught" -> lesson?.kept(
                body.opt("read")?.let { context.said(it.toString()) },
                body.opt("why")?.let { context.said(it.toString()) }
            )
        }
    }

    private fun hearing(body: JSONObject) {
        percent = null
        val why = body.opt("why")?.toString()
        if (body.optBoolean(NATURAL)) {
            noNatural = context.said(why.orEmpty())
            return
        }
        line = null
        when (body.getString("state")) {
            "getting_ready" -> percent = body.getInt("percent")
            "failed" -> line = context.said(why.orEmpty())
        }
    }

    // owner shows whether xenon knows the person's voice, and while teaching, the takes kept; after the last,
    // teaching is done.
    private fun owner(body: JSONObject) {
        knowsYou = body.getBoolean("taught")
        val lesson = lesson?.takeIf { it.stage == Lesson.Stage.Taking } ?: return
        lesson.took(body.getInt("takes"))
        if (lesson.stage != Lesson.Stage.Done) return
        call("teach", JSONObject().put("on", false)) {}
        notYou = false
        listen()
        if (lesson.wakeAfter) {
            wake(true)
        } else if (wake) {
            tellHearing()
        }
    }

    // talked shows talking on or off, whoever turned it; turned on, an old line no longer holds.
    private fun talked(on: Boolean) {
        if (on == talking) return
        talking = on
        words = ""
        notYou = false
        if (on) line = null
        mouth.inCall(on)
        listen()
    }

    private fun turnWake(on: Boolean) {
        wake = on
        saved.edit().putBoolean(WAKE, on).apply()
        listen()
    }

    // tellHearing tells Go whether the wake word is on, the chat it talks in, whether the mic cancels echo,
    // whether anyone's voice is answered, and whether xenon speaks in the natural voice; each time, Go also starts the wake word over, as after the mic opens.
    private fun tellHearing() {
        val args =
            JSONObject().put("wake", wake).put("chat", chat.orEmpty()).put(
                "cancelsEcho",
                AcousticEchoCanceler.isAvailable()
            )
                .put("anyone", !onlyMine).put("natural", natural)
        call("hearing", args, ::teachFirst) {}
    }

    // teachFirst shows why Go refused; with only the person's voice answered, Go waits to wake or talk until it
    // knows their voice, so the wake switch or the mic button shows teaching first; the wake word turns on once it's done.
    private fun teachFirst(why: String) {
        if (TEACH_FIRST !in why) {
            line = context.said(why)
            return
        }
        if (lesson == null) learn(wakeAfter = wake)
        turnWake(false)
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
            level = 0f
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

    // call makes a call to Go off the main thread, then does done with its answer on the main thread, or failed with Go's why.
    private fun call(
        name: String,
        args: JSONObject,
        failed: (String) -> Unit = { line = context.said(it) },
        done: (String) -> Unit
    ) {
        thread {
            val answer = runCatching { call(name, args.toString()) }
            main.post { answer.fold(done) { failed(it.message.orEmpty()) } }
        }
    }

    companion object {
        /** TOPICS are the events Voice takes; "speak" and "hush" go straight to the mouth, in Go's order. */
        val TOPICS =
            setOf("hearing", "heard", "not_owner", "woke", "talk", "speaking", "owner", "taught")
        private const val WAKE = "wake"
        private const val ONLY_MINE = "only_mine"
        private const val NATURAL = "natural"
        private const val TEACH_FIRST = "voice.teach_first"
    }
}
