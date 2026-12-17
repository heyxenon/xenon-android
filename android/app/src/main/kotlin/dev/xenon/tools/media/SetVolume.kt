package dev.xenon.tools.media

import android.content.Context
import android.media.AudioManager
import dev.xenon.devices.failure
import dev.xenon.tools.Tool
import org.json.JSONObject

// SetVolume turns the TV's volume up or down by steps, showing the volume bar as the remote does.
class SetVolume(private val context: Context) : Tool {
    override val name = "set_volume"

    override fun run(args: JSONObject): JSONObject {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio.isVolumeFixed) throw failure("tools.volume_fixed")
        val steps = args.getInt("steps")
        if (steps == 0) throw failure("tools.volume_steps")
        val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volume = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + steps).coerceIn(0, most)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, AudioManager.FLAG_SHOW_UI)
        return JSONObject().put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC)).put(
            "most",
            most
        )
    }
}
