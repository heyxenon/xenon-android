package dev.xenon.access

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner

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
// service; screen is where the person switches it on. hint tells the model
// anything more the person may need to know.
class Setting(
    val screen: Intent,
    what: String,
    val hint: String = "",
    private val on: (Context) -> Boolean,
) : Access(what) {
    override fun granted(context: Context) = on(context)
}

// InFront is xenon's screen in front: Android lets an app start another
// app's screen only from there, unless something else exempts it. Xenon can't
// ask for it, so the model gets askToOpen, which asks the person to open xenon.
class InFront(val askToOpen: String) : Access("to be open") {
    override fun granted(context: Context) =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
}
