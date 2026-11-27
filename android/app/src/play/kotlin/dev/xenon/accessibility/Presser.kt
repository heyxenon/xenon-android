package dev.xenon.accessibility

import android.accessibilityservice.AccessibilityService
import androidx.compose.runtime.Composable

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

/** TurnOnPresser has nothing to turn on in the Play build. */
@Composable
fun TurnOnPresser() = Unit
