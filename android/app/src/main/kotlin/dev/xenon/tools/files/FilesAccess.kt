package dev.xenon.tools.files

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import dev.xenon.access.Access
import dev.xenon.access.Permission
import dev.xenon.access.Setting
import dev.xenon.shared.R

// filesAccess lets xenon reach the person's files outside its own folder.
// Android 11 and later grant it in Settings; older versions ask for the
// storage permission.
fun filesAccess(context: Context): Access {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        return Permission(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            R.string.access_your_files,
            R.string.access_needs_files
        )
    }
    val screen =
        Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
    return Setting(screen, R.string.access_your_files, needs = R.string.access_needs_files) {
        Environment.isExternalStorageManager()
    }
}
