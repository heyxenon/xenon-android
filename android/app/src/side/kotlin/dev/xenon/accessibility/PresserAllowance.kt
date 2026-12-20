package dev.xenon.accessibility

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import dev.xenon.access.Access
import dev.xenon.fireTv
import dev.xenon.permissions.Allowance
import dev.xenon.shared.R

// One Accessibility service reads and taps for the tools and presses for
// the other devices, so it's one row. Android 13 blocks it for apps
// installed from a file until App info allows it, so a second tap opens App info.
// A Fire TV keeps other apps' accessibility services off, so xenon sees it and
// presses its remote instead.
fun presserAllowance(context: Context, ask: (List<Access>) -> Unit): Allowance {
    fireTv?.let { tv ->
        val accesses = listOf(tv.screen.access, tv.remote.access)
        return Allowance(R.drawable.icon_control, R.string.permissions_tv_remote, { c ->
            accesses.all { it.granted(c) }
        }) { ask(accesses) }
    }
    val tried = context.getSharedPreferences("presser", Context.MODE_PRIVATE)
    return Allowance(
        R.drawable.icon_control,
        R.string.permissions_accessibility,
        { Presser.current != null },
        about = R.string.presser_advanced_protection
    ) {
        // Android lists "Allow restricted settings" in App info only after the
        // person has tried xenon in Accessibility, so that screen comes first.
        val appInfo = tried.getBoolean(TRIED, false) && context.installedFromFile()
        val screen = if (appInfo) {
            Toast.makeText(context, R.string.presser_restricted, Toast.LENGTH_LONG).show()
            // Accessibility is next once restricted settings are allowed.
            tried.edit().putBoolean(TRIED, false).apply()
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        } else {
            tried.edit().putBoolean(TRIED, true).apply()
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
        context.startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private const val TRIED = "tried"

private fun Context.installedFromFile() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    packageManager.getInstallSourceInfo(packageName).packageSource in
    listOf(
        PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
        PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
    )
