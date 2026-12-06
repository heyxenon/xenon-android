package dev.xenon.tools.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import dev.xenon.isTv

// Openable is an app the launcher shows, with the category it shows it by.
data class Openable(val app: ResolveInfo, val category: String)

// openable lists the apps that can be opened. A TV shows its TV apps first,
// then the phone apps it can open too, each app once.
fun Context.openable(): List<Openable> {
    val categories = if (isTv) listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER) else listOf(Intent.CATEGORY_LAUNCHER)
    return categories
        .flatMap { category -> packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0).map { Openable(it, category) } }
        .distinctBy { it.app.activityInfo.packageName to it.app.activityInfo.name }
}

// launch opens the app with this name or package and returns it. The exact
// name or package wins, so "Phone" doesn't open "Phone Link".
fun Context.launch(wanted: String): ResolveInfo {
    val apps = openable()
    val (app, category) = apps.firstOrNull { it.app.activityInfo.packageName == wanted || it.app.loadLabel(packageManager).toString().equals(wanted, ignoreCase = true) }
        ?: apps.firstOrNull { it.app.loadLabel(packageManager).contains(wanted, ignoreCase = true) }
        ?: error("There is no app named $wanted.")
    val open = Intent(Intent.ACTION_MAIN)
        .addCategory(category)
        .setClassName(app.activityInfo.packageName, app.activityInfo.name)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(open)
    return app
}
