package dev.xenon

import android.content.Context
import dev.xenon.access.Access
import dev.xenon.access.InFront
import dev.xenon.files.fileCalls
import dev.xenon.files.folderAccess
import dev.xenon.tools.AppTools
import dev.xenon.tools.Tool
import dev.xenon.tools.apps.OpenApp
import org.json.JSONObject

// The play build keeps to Google Play's rules: no accessibility service, so
// another of the person's devices types and taps on this phone as its
// Bluetooth keyboard; files in the folders the person grants
// (files/Folders.kt); and no location all the time, so no place plugins.

// flavorTools are this build's own phone tools.
fun AppTools.flavorTools(context: Context): List<Tool> = listOf(OpenApp(context, startsScreens))

// tvFlavorTools are this build's own TV tools.
fun tvFlavorTools(context: Context): List<Tool> = listOf(OpenApp(context, startsScreens))

// Android lets the app start other apps' screens only while it's in front.
val startsScreens: Access = InFront()

// Location all the time is never asked for.
const val BACKGROUND_LOCATION = false

// Place plugins need location all the time, so the play build has none.
const val PLACE_PLUGINS = false

// Ring shows a heads-up notice, as the play build has no full-screen intents.
const val FULL_SCREEN_RING = false

// The play build sends no usage counts, so it has no switch for them.
const val SHARES_USAGE = false

fun filesAccess(context: Context): Access = folderAccess(context)

fun flavorCalls(context: Context): Map<String, (JSONObject) -> JSONObject> = fileCalls(context)
