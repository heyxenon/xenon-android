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
sealed class Access(val what: (Context) -> String, @StringRes val needs: Int) {
    abstract fun granted(context: Context): Boolean
}

// Permission is a runtime permission, asked for in the system dialog.
class Permission private constructor(val name: String, what: (Context) -> String, @StringRes needs: Int) : Access(what, needs) {
    constructor(name: String, what: String, @StringRes needs: Int = R.string.access_needs) : this(name, { what }, needs)

    constructor(name: String, @StringRes what: Int, @StringRes needs: Int = R.string.access_needs) : this(name, { it.getString(what) }, needs)

    override fun granted(context: Context) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
}

// Setting is access only the Settings app grants, like an accessibility
// service; screen is where the person switches it on. hint tells the model
// anything more the person may need to know.
class Setting private constructor(
    val screen: Intent,
    what: (Context) -> String,
    val hint: (Context) -> String,
    @StringRes needs: Int,
    private val on: (Context) -> Boolean,
) : Access(what, needs) {
    constructor(screen: Intent, @StringRes what: Int, @StringRes hint: Int? = null, @StringRes needs: Int = R.string.access_needs, on: (Context) -> Boolean) :
        this(screen, { it.getString(what) }, { c -> hint?.let { c.getString(it) }.orEmpty() }, needs, on)

    constructor(screen: Intent, what: String, @StringRes needs: Int = R.string.access_needs, on: (Context) -> Boolean) :
        this(screen, { what }, { "" }, needs, on)

    override fun granted(context: Context) = on(context)
}

// InFront is xenon's screen in front: Android lets an app start another
// app's screen only from there, unless something else exempts it. xenon can't
// ask for it, so the model gets askToOpen, which asks the person to open xenon.
class InFront(@StringRes val askToOpen: Int) : Access({ "to be open" }, R.string.access_needs) {
    override fun granted(context: Context) =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
}
