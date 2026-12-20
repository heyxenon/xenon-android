package dev.xenon.tools.screen.guard

import android.graphics.PointF
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import dev.xenon.tools.screen.ScreenService
import dev.xenon.tools.screen.read.ScreenContent

// The apps that ask the person for permissions: the permission
// controller, the package installer before Android 10, and Xiaomi's own.
private val PERMISSION_PROMPTS = setOf(
    "com.google.android.permissioncontroller",
    "com.android.permissioncontroller",
    "com.google.android.packageinstaller",
    "com.android.packageinstaller",
    "com.lbe.security.miui"
)

// The apps whose pages switch xenon's access on and off: Settings, and
// Xiaomi's App info.
private val SETTINGS_APPS = setOf("com.android.settings", "com.miui.securitycenter")

// failIfPermissionPrompt fails where acting could give xenon more access
// than the person gave it: Android's permission dialogs, and in Settings
// whatever names xenon. Reading any of them is fine. element and places
// are what the action touches.
fun ScreenService.failIfPermissionPrompt(
    element: ScreenContent.Element? = null,
    places: List<PointF> = emptyList()
) {
    val root = frontRoot() ?: error("No window is in front that xenon can read.")
    val prompt = when (root.packageName?.toString()) {
        in PERMISSION_PROMPTS -> true
        in SETTINGS_APPS -> namesXenon(root, element, places)
        else -> false
    }
    if (prompt) error("That's a permission prompt; the person has to answer it themselves.")
}

// namesXenon is whether a Settings window names xenon, in any case, where
// it matters: in its title, in plain text such as a page's heading or a
// dialog's question, or in what the action touches. A row of a list has
// actions, so xenon's row there stops only taps on that row.
private fun ScreenService.namesXenon(
    root: AccessibilityNodeInfo,
    element: ScreenContent.Element?,
    places: List<PointF>
): Boolean {
    val xenon = appName(packageName)
    if (root.window?.title?.toString()?.contains(xenon, ignoreCase = true) == true) return true
    val elements = ScreenContent.read(root, "").elements.values
    // Elements come parents first, so the last that holds a place is innermost.
    val touched =
        listOfNotNull(element) +
            places.mapNotNull { place -> elements.lastOrNull { it.holds(place) } }
    return elements.any { it.actions.isEmpty() && it.label.contains(xenon, ignoreCase = true) } ||
        touched.any { it.label.contains(xenon, ignoreCase = true) }
}

private fun ScreenContent.Element.holds(place: PointF): Boolean {
    val bounds = Rect()
    node.getBoundsInScreen(bounds)
    return bounds.contains(place.x.toInt(), place.y.toInt())
}
