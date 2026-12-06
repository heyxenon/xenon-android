package dev.xenon.access

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import dev.xenon.shared.R

// what names the access for the model, as in "your calendar"; needs is the
// person's whole sentence for it, as each language orders it.
sealed class Access(@StringRes val what: Int, @StringRes val needs: Int) {
    abstract fun granted(context: Context): Boolean
}

// Permission is a runtime permission, asked for in the system dialog.
class Permission(val name: String, @StringRes what: Int, @StringRes needs: Int = R.string.access_needs) : Access(what, needs) {
    override fun granted(context: Context) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
}

// Setting is access only the Settings app grants, like an accessibility
// service; screen is where the person switches it on. hint tells the model
// anything more the person may need to know.
class Setting(
    val screen: Intent,
    @StringRes what: Int,
    @StringRes val hint: Int? = null,
    @StringRes needs: Int = R.string.access_needs,
    private val on: (Context) -> Boolean,
) : Access(what, needs) {
    override fun granted(context: Context) = on(context)
}

// InFront is xenon's screen in front: Android lets an app start another
// app's screen only from there, unless something else exempts it. xenon can't
// ask for it, so the model gets askToOpen, which asks the person to open xenon.
class InFront(@StringRes val askToOpen: Int) : Access(R.string.access_to_be_open, R.string.access_needs) {
    override fun granted(context: Context) =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
}
