package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.tools.apps.ListApps
import dev.xenon.tools.apps.OpenApp
import dev.xenon.tools.files.filesAccess
import dev.xenon.tools.media.SetVolume
import dev.xenon.tools.screen.keys.Press
import dev.xenon.tools.screen.keys.Type
import dev.xenon.tools.screen.read.Screen

// TvTools are the tools this app offers on a TV, one per line in alphabetical order.
class TvTools(context: Context, gate: Gate) : AppTools(gate) {
    override val all = listOf(
        ListApps(context),
        OpenApp(context),
        Press(context),
        Screen(),
        SetVolume(context),
        Type(),
    )

    override val accesses = mapOf(
        "files" to filesAccess(context),
    )
}
