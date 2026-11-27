package dev.xenon.access

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions

// Asker asks the person for what a tool lacks, from an activity. Make it
// before the activity starts, as Android requires of permission requests.
class Asker(private val activity: ComponentActivity) {
    // A permission still denied that Android won't ask for again can only be
    // allowed in App info. Notifications aren't worth sending the person there.
    private val request = activity.registerForActivityResult(RequestMultiplePermissions()) { answers ->
        val refused = answers.filter { (name, allowed) -> !allowed && name != NOTIFICATIONS }
        if (refused.keys.any { !activity.shouldShowRequestPermissionRationale(it) }) {
            val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
            activity.startActivity(appInfo)
        }
    }

    // ask shows the permission dialog for what's still lacking, or else asks
    // xenon's own question, or else opens the first setting's screen. The dialog asks for notifications too, as the
    // gate's notice needs them on Android 13 and later.
    fun ask(missing: List<Access>) {
        val stillMissing = missing.filterNot { it.granted(activity) }
        if (stillMissing.isEmpty()) return
        val permissions = stillMissing.filterIsInstance<Permission>().map { it.name } + missingNotifications()
        val question = stillMissing.filterIsInstance<Question>().firstOrNull()
        if (permissions.isNotEmpty()) {
            request.launch(permissions.toTypedArray())
        } else if (question != null) {
            question.ask()
        } else {
            // Started as a new task, the setting's screen shows in front of any
            // Settings pages the person left open.
            val setting = stillMissing.filterIsInstance<Setting>().firstOrNull() ?: return
            activity.startActivity(Intent(setting.screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun missingNotifications(): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return emptyList()
        if (activity.checkSelfPermission(NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return emptyList()
        return listOf(NOTIFICATIONS)
    }

    private companion object {
        const val NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS
    }
}
