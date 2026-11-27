package dev.xenon.tools.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo

// launch opens the app with this name or package and returns it. The exact
// name or package wins, so "Phone" doesn't open "Phone Link".
fun Context.launch(wanted: String): ResolveInfo {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = packageManager.queryIntentActivities(launcher, 0)
    val app = apps.firstOrNull { it.activityInfo.packageName == wanted || it.loadLabel(packageManager).toString().equals(wanted, ignoreCase = true) }
        ?: apps.firstOrNull { it.loadLabel(packageManager).contains(wanted, ignoreCase = true) }
        ?: error("There is no app named $wanted.")
    val open = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(app.activityInfo.packageName, app.activityInfo.name)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(open)
    return app
}
