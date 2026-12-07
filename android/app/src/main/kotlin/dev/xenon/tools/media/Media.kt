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
        context.pressMediaKey(keys[what] ?: error("do is play, pause, next or previous."))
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

// pressMediaKey presses and lets go of a media key, such as KeyEvent.KEYCODE_MEDIA_PLAY.
fun Context.pressMediaKey(key: Int) {
    val audio = getSystemService(AudioManager::class.java)
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
}
