package dev.xenon.permissions

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import dev.xenon.shared.R

// Disclosure says what xenon does with an access before Android asks for it,
// as Google Play requires for notifications and location in the background.
// Continue goes on to the access's Settings screen, or asks for permissions.
class Disclosure : ComponentActivity() {
    private val request = registerForActivityResult(RequestMultiplePermissions()) { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlertDialog.Builder(this)
            .setMessage(intent.getIntExtra(TEXT, 0))
            .setPositiveButton(R.string.common_continue) { _, _ -> goOn() }
            .setNegativeButton(R.string.common_not_now) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun goOn() {
        intent.getStringArrayExtra(PERMISSIONS)?.let { return request.launch(it) }
        IntentCompat.getParcelableExtra(intent, SCREEN, Intent::class.java)?.let(::startActivity)
        finish()
    }

    companion object {
        private const val TEXT = "text"
        private const val SCREEN = "screen"
        private const val PERMISSIONS = "permissions"

        // before shows text, then screen, a Settings screen.
        fun before(context: Context, @StringRes text: Int, screen: Intent): Intent =
            Intent(context, Disclosure::class.java).putExtra(TEXT, text).putExtra(SCREEN, screen)

        // asking shows text, then asks for permissions.
        fun asking(context: Context, @StringRes text: Int, permissions: List<String>): Intent =
            Intent(context, Disclosure::class.java)
                .putExtra(TEXT, text)
                .putExtra(PERMISSIONS, permissions.toTypedArray())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
