package dev.xenon

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import dev.xenon.access.Access
import dev.xenon.access.Permission
import dev.xenon.access.Setting
import dev.xenon.shared.R
import dev.xenon.tools.AppTools
import dev.xenon.tools.Do
import dev.xenon.tools.Tool
import dev.xenon.tools.apps.OpenAppOnScreen
import dev.xenon.tools.device.LockScreen
import dev.xenon.tools.screen.ScreenAccess
import dev.xenon.tools.screen.keys.Press
import dev.xenon.tools.screen.keys.PressKey
import dev.xenon.tools.screen.keys.Type
import dev.xenon.tools.screen.read.Screen
import dev.xenon.tools.screen.touch.Drag
import dev.xenon.tools.screen.touch.Pinch
import dev.xenon.tools.screen.touch.Swipe
import dev.xenon.tools.screen.touch.Tap
import dev.xenon.tools.screen.touch.TapAt
import dev.xenon.tools.tv.FirePress
import dev.xenon.tools.tv.FireScreen
import dev.xenon.tools.tv.FireTv
import dev.xenon.tools.tv.FireType
import org.json.JSONObject

// What the side build has that the play one leaves out: reading and pressing
// on the screen (ScreenService), all files, and asking for location all the
// time before a place plugin needs it.

// flavorTools are this build's own phone tools, one per line in alphabetical order.
fun AppTools.flavorTools(context: Context): List<Tool> = listOf(
    Do(this),
    Drag(),
    LockScreen(),
    OpenAppOnScreen(context),
    Pinch(),
    PressKey(),
    Screen(),
    Swipe(),
    Tap(),
    TapAt(),
    Type()
)

// tvFlavorTools are this build's own TV tools. A Fire TV's press, read and
// type through fireTv, as Fire OS keeps other apps' accessibility services off.
fun tvFlavorTools(context: Context): List<Tool> = listOf(
    OpenAppOnScreen(context, fireTv),
    fireTv?.let(::FirePress) ?: Press(context),
    fireTv?.let(::FireScreen) ?: Screen(),
    fireTv?.let(::FireType) ?: Type()
)

// fireTv is a Fire TV's screen and remote, or null on other devices.
val fireTv by lazy { XenonApp.app.let { if (FireTv.on(it)) FireTv(it) else null } }

// A running accessibility service lets the app start other apps' screens
// from the background.
val startsScreens: Access = ScreenAccess

// The Permissions page asks for location all the time up front.
const val BACKGROUND_LOCATION = true

// Plugins may wait for the person to arrive at or leave a place.
const val PLACE_PLUGINS = true

// Ring opens its ringing screen over the lock screen.
const val FULL_SCREEN_RING = true

// The person may share usage counts.
const val SHARES_USAGE = true

// filesAccess lets xenon reach the person's files outside its own folder.
// Android 11 and later grant it in Settings; older versions ask for the
// storage permission.
fun filesAccess(context: Context): Access? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        return Permission(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            R.string.access_your_files,
            R.string.access_needs_files
        )
    }
    val screen =
        Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
    return Setting(screen, R.string.access_your_files, needs = R.string.access_needs_files) {
        Environment.isExternalStorageManager()
    }
}

// The side build reads files by path, so Go asks its app nothing more.
fun flavorCalls(context: Context): Map<String, (JSONObject) -> JSONObject> = emptyMap()
