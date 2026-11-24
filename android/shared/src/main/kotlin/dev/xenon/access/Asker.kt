package dev.xenon.access

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions

// Asker asks the person for what a tool lacks, from an activity. Make it
// before the activity starts, as Android requires of permission requests.
class Asker(private val activity: ComponentActivity) {
    // A permission still denied that Android won't ask for again can only be
    // allowed in App info.
    private val request = activity.registerForActivityResult(RequestMultiplePermissions()) { answers ->
        if (answers.any { (name, allowed) -> !allowed && !activity.shouldShowRequestPermissionRationale(name) }) {
            val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
            activity.startActivity(appInfo)
        }
    }

    // ask shows the permission dialog, or else opens the first setting's screen.
    fun ask(missing: List<Access>) {
        val permissions = missing.filterIsInstance<Permission>().map { it.name }
        if (permissions.isNotEmpty()) {
            request.launch(permissions.toTypedArray())
        } else {
            missing.filterIsInstance<Setting>().firstOrNull()?.let { activity.startActivity(it.screen) }
        }
    }
}
