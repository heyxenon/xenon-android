package dev.xenon.tools.media

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import dev.xenon.tools.Tool
import org.json.JSONObject

// Media presses a media key, which reaches whichever app plays now, as headphones' buttons do.
class Media(private val context: Context) : Tool {
    override val name = "media"

    override fun run(args: JSONObject): JSONObject {
        val what = args.getString("do")
        val key = keys[what] ?: error("do is play, pause, next or previous.")
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
        return JSONObject()
    }

    private companion object {
        val keys = mapOf(
            "play" to KeyEvent.KEYCODE_MEDIA_PLAY,
            "pause" to KeyEvent.KEYCODE_MEDIA_PAUSE,
            "next" to KeyEvent.KEYCODE_MEDIA_NEXT,
            "previous" to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        )
    }
}
