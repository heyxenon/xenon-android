package dev.xenon.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.xenon.XenonApp
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * HearFile is for tests, from adb: it makes xenon quiet, its speech only
 * counted by a Clock; turns talking on or off, as the mic button does; or has
 * xenon hear a 16 kHz WAV or .f32 file as if from the mic, at its pace.
 * adb shell am broadcast -n dev.xenon/.voice.HearFile --ez quiet true
 * adb shell am broadcast -n dev.xenon/.voice.HearFile --ez talk true
 * adb shell am broadcast -n dev.xenon/.voice.HearFile --es path /data/user/0/dev.xenon/files/hello.wav
 */
class HearFile : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = XenonApp.app
        if (intent.getBooleanExtra("quiet", false)) app.voice.mouth = Clock()
        if (intent.hasExtra("talk")) app.voice.talk(intent.getBooleanExtra("talk", false))
        val path = intent.getStringExtra("path") ?: return
        thread { runCatching { app.call("hear_file", JSONObject().put("path", path).toString()) } }
    }
}
