package dev.xenon.tools.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import dev.xenon.devices.failure
import dev.xenon.isTv

// launcherCategory is how the home screen finds apps; a TV's lists its TV apps.
val Context.launcherCategory get() =
    if (isTv) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER

// launch opens the app with this name or package and returns it. The exact
// name or package wins, so "Phone" doesn't open "Phone Link".
fun Context.launch(wanted: String): ResolveInfo {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(launcherCategory)
    val apps = packageManager.queryIntentActivities(launcher, 0)
    val app =
        apps.firstOrNull {
            it.activityInfo.packageName == wanted ||
                it.loadLabel(packageManager).toString().equals(wanted, ignoreCase = true)
        }
            ?: apps.firstOrNull { it.loadLabel(packageManager).contains(wanted, ignoreCase = true) }
            ?: throw failure("tools.no_app", "name" to wanted)
    val open = Intent(Intent.ACTION_MAIN)
        .addCategory(launcherCategory)
        .setClassName(app.activityInfo.packageName, app.activityInfo.name)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(open)
    return app
}
