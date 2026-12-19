package dev.xenon

import android.content.Context
import dev.xenon.access.Access
import dev.xenon.access.InFront
import dev.xenon.shared.R
import dev.xenon.tools.AppTools
import dev.xenon.tools.Tool
import dev.xenon.tools.apps.OpenApp

// The play build keeps to Google Play's rules: no accessibility service, no
// notice access, files only in xenon's own folder, and location only while
// xenon is in use.

// flavorTools are this build's own phone tools.
fun AppTools.flavorTools(context: Context): List<Tool> = listOf(OpenApp(context, startsScreens))

// tvFlavorTools are this build's own TV tools.
fun tvFlavorTools(context: Context): List<Tool> = listOf(OpenApp(context, startsScreens))

// Android lets the app start other apps' screens only while it's in front.
val startsScreens: Access = InFront(R.string.access_open_xenon_here)

fun noticeAccesses(context: Context): List<Access> = emptyList()

const val BACKGROUND_LOCATION = false

val flavorHears = emptyList<String>()

fun filesAccess(context: Context): Access? = null
