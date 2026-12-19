package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.tools.apps.ListApps
import dev.xenon.tools.apps.OpenApp
import dev.xenon.tools.media.SetVolume
import dev.xenon.tools.screen.keys.Press
import dev.xenon.tools.screen.keys.Type
import dev.xenon.tools.screen.read.Screen
import dev.xenon.tools.tv.FirePress
import dev.xenon.tools.tv.FireScreen
import dev.xenon.tools.tv.FireTv
import dev.xenon.tools.tv.FireType

// TvTools are the tools this app offers on a TV, one per line in alphabetical
// order. A Fire TV's press, read and type through fireTv, as Fire OS keeps
// other apps' accessibility services off.
class TvTools(context: Context, gate: Gate, fireTv: FireTv?) : AppTools(gate) {
    override val all = listOf(
        ListApps(context),
        OpenApp(context, fireTv),
        fireTv?.let(::FirePress) ?: Press(context),
        fireTv?.let(::FireScreen) ?: Screen(),
        SetVolume(context),
        fireTv?.let(::FireType) ?: Type()
    )
}
