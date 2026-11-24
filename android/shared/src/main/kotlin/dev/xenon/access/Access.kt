package dev.xenon.access

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

// Access is something a tool can't run without. what names it for the
// person, as in "Xenon needs your calendar".
sealed class Access(val what: String) {
    abstract fun granted(context: Context): Boolean
}

// Permission is a runtime permission, asked for in the system dialog.
class Permission(val name: String, what: String) : Access(what) {
    override fun granted(context: Context) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
}

// Setting is access only the Settings app grants, like an accessibility
// service; screen is where the person switches it on.
class Setting(val screen: Intent, what: String, private val on: (Context) -> Boolean) : Access(what) {
    override fun granted(context: Context) = on(context)
}
