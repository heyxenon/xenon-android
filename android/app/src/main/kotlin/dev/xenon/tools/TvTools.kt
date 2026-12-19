package dev.xenon.tools

import android.content.Context
import dev.xenon.access.Gate
import dev.xenon.tools.apps.ListApps
import dev.xenon.tools.media.SetVolume
import dev.xenon.tvFlavorTools

// TvTools are the tools this app offers on a TV, one per line in alphabetical
// order, then the build's own (Flavor.kt).
class TvTools(context: Context, gate: Gate) : AppTools(gate) {
    override val all = listOf(
        ListApps(context),
        SetVolume(context)
    ) + tvFlavorTools(context)
}
