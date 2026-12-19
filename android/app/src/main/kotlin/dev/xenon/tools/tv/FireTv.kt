package dev.xenon.tools.tv

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import dev.xenon.XenonApp
import dev.xenon.devices.failure
import dev.xenon.sharing.captureIntent
import kotlin.concurrent.thread
import org.json.JSONObject

// FireTv is a Fire TV's screen and remote, which its tools use in place of an
// accessibility service. It sees and pairs by itself, so nobody answers
// anything on the TV: once screen capture is allowed for good, Fire OS grants
// it without asking, and the remote's PIN is read off the screen.
class FireTv(private val context: Context) {
    val remote = FireRemote(context)
    val screen = TvScreen(context)

    // see starts seeing the TV when xenon doesn't yet, as after it starts.
    fun see() {
        if (screen.seen) return
        context.startActivity(TvCapture.intent(context, pair = false))
        val until = SystemClock.uptimeMillis() + CAPTURE_WAIT_MS
        while (!screen.seen && SystemClock.uptimeMillis() < until) Thread.sleep(POLL_MS)
        if (!screen.seen) throw failure("tools.tv_unseen")
    }

    // control readies the remote, pairing it first when it isn't.
    fun control() {
        if (remote.paired) return
        see()
        remote.pair(screen::pin)
    }

    // shown is what an action leaves on the TV once it settles: its picture,
    // or nothing while xenon can't see it.
    fun shown(): JSONObject {
        Thread.sleep(SETTLE_MS)
        return runCatching {
            see()
            JSONObject().put("picture", screen.picture())
        }.getOrDefault(JSONObject())
    }

    companion object {
        private const val SETTLE_MS = 700L
        private const val POLL_MS = 100L

        // Long enough for the person to answer Android's prompt the first time.
        private const val CAPTURE_WAIT_MS = 30_000L

        fun on(context: Context) = context.packageManager.hasSystemFeature(FireRemote.FIRE_TV)
    }
}

// TvCapture asks Android to see the TV, and with pair, then pairs the remote.
// It runs in a task of its own, so the TV goes back to what it showed.
class TvCapture : ComponentActivity() {
    private val asking = registerForActivityResult(StartActivityForResult()) { result ->
        val tv = XenonApp.app.fireTv
        val grant = result.data
        if (tv != null && result.resultCode == RESULT_OK && grant != null) {
            tv.screen.allow(result.resultCode, grant)
            if (intent.getBooleanExtra(PAIR, false)) pair(tv)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) asking.launch(captureIntent())
    }

    private fun pair(tv: FireTv) = thread {
        runCatching { tv.control() }.onFailure { Log.w("xenon", "the TV's remote didn't pair", it) }
    }

    companion object {
        private const val PAIR = "pair"

        fun intent(context: Context, pair: Boolean): Intent = Intent(context, TvCapture::class.java)
            .putExtra(PAIR, pair)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
