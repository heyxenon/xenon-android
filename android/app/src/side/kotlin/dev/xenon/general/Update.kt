package dev.xenon.general

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.net.ConnectivityManager
import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.xenon.BuildConfig
import dev.xenon.MainActivity
import dev.xenon.XenonApp
import dev.xenon.model.ChoiceMark
import dev.xenon.model.ChoiceRow
import dev.xenon.model.RowDivider
import dev.xenon.said
import dev.xenon.shared.R
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Update keeps the sideloaded build current: Go downloads and checks a newer
// build, and Android's package installer puts it in place.
object Update {
    private sealed interface Status {
        data object Idle : Status

        data object Checking : Status

        data object UpToDate : Status

        data class Failed(val why: String) : Status
    }

    private class Ready(val version: String, val file: File)

    private var status by mutableStateOf<Status>(Status.Idle)
    private var ready by mutableStateOf<Ready?>(null)
    private var installing by mutableStateOf(false)
    private var installFailed by mutableStateOf(false)

    // Go fetches at most once a day, so the daily work only needs a network.
    fun keepUpdated(context: Context) {
        if (BuildConfig.DEBUG) return
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val daily =
            PeriodicWorkRequestBuilder<Daily>(1, TimeUnit.DAYS).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "update",
            ExistingPeriodicWorkPolicy.KEEP,
            daily
        )
    }

    @Composable
    fun Rows() {
        if (BuildConfig.DEBUG) return
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { check(context, now = false) } }
        RowDivider()
        ChoiceRow(
            stringResource(R.string.general_check),
            statusLine(),
            ChoiceMark.None,
            failed = status is Status.Failed,
            enabled = status != Status.Checking && !installing
        ) { scope.launch(Dispatchers.IO) { check(context, now = true) } }
        val ready = ready ?: return
        val restart: () -> Unit = { scope.launch(Dispatchers.IO) { install(context) } }
        RowDivider()
        ChoiceRow(
            stringResource(R.string.general_ready, ready.version),
            installLine(),
            ChoiceMark.None,
            failed = installFailed,
            enabled = !installing,
            trailing = {
                TextButton(restart, enabled = !installing) {
                    Text(stringResource(R.string.general_restart))
                }
            },
            onClick = restart
        )
    }

    @Composable
    private fun statusLine() = when (val status = status) {
        Status.Idle -> null
        Status.Checking -> stringResource(R.string.general_checking)
        Status.UpToDate -> stringResource(R.string.general_up_to_date)
        is Status.Failed -> status.why
    }

    @Composable
    private fun installLine() = when {
        installing -> stringResource(R.string.general_installing)
        installFailed -> stringResource(R.string.general_install_failed)
        else -> null
    }

    // Without now, Go fetches at most once a day and waits for a network that costs nothing; its failures
    // then stay quiet, as the person didn't ask.
    private fun check(context: Context, now: Boolean) {
        if (now) status = Status.Checking
        val asked = JSONObject()
            .put("platform", "android")
            .put("build", BuildConfig.VERSION_CODE)
            .put(
                "metered",
                context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
            )
            .put("now", now)
        try {
            val answer =
                JSONObject(
                    (context.applicationContext as XenonApp).call("update", asked.toString())
                )
            ready =
                answer.optString("file").ifEmpty { null }?.let {
                    Ready(answer.getString("version"), File(it))
                }
            if (now) status = if (ready == null) Status.UpToDate else Status.Idle
        } catch (e: Exception) {
            if (now) status = Status.Failed(context.said(e.message.orEmpty()))
        }
    }

    private fun install(context: Context) {
        val file = ready?.file ?: return
        installing = true
        installFailed = false
        try {
            commit(context, file)
        } catch (e: Exception) {
            failed()
        }
    }

    private fun failed() {
        installing = false
        installFailed = true
    }

    // Android ends this process once the new build is in; Running's start receiver brings xenon back.
    private fun commit(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = SessionParams(SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.S
        ) {
            params.setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite(file.name, 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Mutable, as the installer adds the outcome to it.
            val done =
                PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, Installed::class.java),
                    PendingIntent.FLAG_MUTABLE
                )
            session.commit(done.intentSender)
        }
    }

    // Android updates an app without asking only when the app installed itself, from Android 12.
    private fun installsItself(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName ==
        context.packageName

    class Installed : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(
                PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE
            )
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> confirm(context, intent)

                PackageInstaller.STATUS_SUCCESS -> Unit

                // The person said no to Android's question.
                PackageInstaller.STATUS_FAILURE_ABORTED -> installing = false

                else -> failed()
            }
        }

        private fun confirm(context: Context, intent: Intent) {
            val question =
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?: return failed()
            context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // A background install never interrupts the person: it waits for a quiet install and no xenon screen in front.
    class Daily(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result {
            check(applicationContext, now = false)
            if (ready != null && installsItself(applicationContext) &&
                MainActivity.resumed == null
            ) {
                install(applicationContext)
            }
            return Result.success()
        }
    }
}
