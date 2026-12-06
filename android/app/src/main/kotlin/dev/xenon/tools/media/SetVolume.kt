package dev.xenon.tools.media

import android.content.Context
import android.media.AudioManager
import dev.xenon.tools.Tool
import org.json.JSONObject

// SetVolume turns the TV's volume up or down by steps, showing the volume bar as the remote does.
class SetVolume(private val context: Context) : Tool {
    override val name = "set_volume"

    override fun run(args: JSONObject): JSONObject {
        val audio = context.getSystemService(AudioManager::class.java)
        check(!audio.isVolumeFixed) { "This TV's volume is set by the sound system it plays through, so xenon can't change it." }
        val steps = args.getInt("steps")
        require(steps != 0) { "steps is how many steps to turn the volume up, or down when negative, never 0." }
        val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volume = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + steps).coerceIn(0, most)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, AudioManager.FLAG_SHOW_UI)
        return JSONObject().put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC)).put("most", most)
    }
}
