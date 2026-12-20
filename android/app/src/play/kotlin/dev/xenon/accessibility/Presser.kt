package dev.xenon.accessibility

import android.content.Context
import dev.xenon.access.Access
import dev.xenon.permissions.Allowance

// Play allows Accessibility mainly for tools that help people with disabilities, so the Play build has no remote control.
class Presser private constructor() {
    fun press(input: String) = Unit

    fun share() = Unit

    companion object {
        val current: Presser? = null
    }
}

// The play build has no Accessibility service, so it has no Accessibility row.
fun presserAllowance(context: Context, ask: (List<Access>) -> Unit): Allowance? = null
