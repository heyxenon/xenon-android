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
import dev.xenon.tools.notices.ActOnNotice
import dev.xenon.tools.notices.NoticeListener
import dev.xenon.tools.notices.ReadNotices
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

// What the side build has that the play one leaves out: reading and pressing
// on the screen (ScreenService), notices (NoticeListener), all files, and
// where the phone is while xenon is in the background.

// flavorTools are this build's own phone tools, one per line in alphabetical order.
fun AppTools.flavorTools(context: Context): List<Tool> = listOf(
    ActOnNotice(context),
    Do(this),
    Drag(),
    LockScreen(),
    OpenAppOnScreen(context),
    Pinch(),
    PressKey(),
    ReadNotices(context),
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

fun noticeAccesses(context: Context): List<Access> = listOf(NoticeListener.access(context))

// Place plugins and where_am_i ask for location all the time.
const val BACKGROUND_LOCATION = true

// What NoticeListener tells plugins of, and Heard's places.
val flavorHears = listOf("notice", "notice_removed", "focus", "place")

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
