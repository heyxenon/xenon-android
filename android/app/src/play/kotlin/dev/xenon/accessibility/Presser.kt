package dev.xenon.accessibility

import androidx.compose.runtime.Composable

// Presser is never on in the Play build, as Play allows Accessibility mainly
// for tools that help people with disabilities: this phone doesn't press on
// itself there, and the others press on it through a Bluetooth buddy.
class Presser private constructor() {
    fun press(input: String) = Unit

    fun share() = Unit

    companion object {
        val current: Presser? = null
    }
}

/** TurnOnPresser has nothing to turn on in the Play build. */
@Composable
fun TurnOnPresser() = Unit
