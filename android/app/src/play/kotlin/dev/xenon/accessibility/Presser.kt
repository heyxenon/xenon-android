package dev.xenon.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Context
import dev.xenon.permissions.Allowance

// Play allows Accessibility mainly for tools that help people with disabilities, so the Play build has no remote control.
class Presser private constructor() {
    fun press(input: String) = Unit

    fun share() = Unit

    companion object {
        val current: Presser? = null

        fun on(service: AccessibilityService) = Unit

        fun off() = Unit
    }
}

// The Play build has no remote control, so its Accessibility row is the tools' own.
fun presserAllowance(context: Context): Allowance? = null
