package dev.xenon.watch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.xenon.voice.Clock
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * HearFile is for tests, from adb: it makes the watch quiet, what comes back
 * only counted by a Clock; turns talking on or off, as the mic button does;
 * or has the watch send a 16 kHz WAV or .f32 file as if from the mic.
 * adb shell am broadcast -n dev.xenon/.watch.HearFile --ez quiet true
 * adb shell am broadcast -n dev.xenon/.watch.HearFile --ez talk true
 * adb shell am broadcast -n dev.xenon/.watch.HearFile --es path /data/user/0/dev.xenon/files/hello.wav
 */
class HearFile : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WatchApp
        if (intent.getBooleanExtra("quiet", false)) app.talk.mouth = Clock()
        if (intent.hasExtra("talk")) app.talk.talk(intent.getBooleanExtra("talk", false))
        val path = intent.getStringExtra("path") ?: return
        thread { runCatching { app.call("hear_file", JSONObject().put("path", path).toString()) } }
    }
}
