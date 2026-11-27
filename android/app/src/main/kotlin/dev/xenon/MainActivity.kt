package dev.xenon

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.icu.text.ListFormatter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.Lifecycle
import dev.xenon.accessibility.Presser
import dev.xenon.chat.ChatScreen
import dev.xenon.design.Look
import dev.xenon.design.Look.Space
import dev.xenon.design.XenonTheme
import dev.xenon.design.said
import dev.xenon.devices.DevicesPage
import dev.xenon.devices.Pairings
import dev.xenon.devices.PeerActions
import dev.xenon.devices.RemoteScreen
import dev.xenon.devices.Said
import dev.xenon.devices.closeRemote
import dev.xenon.firstrun.FirstRun
import dev.xenon.firstrun.JoinFailed
import dev.xenon.firstrun.Joining
import dev.xenon.firstrun.SignIn
import dev.xenon.firstrun.landingSpot
import dev.xenon.model.ModelScreen
import dev.xenon.model.Status
import dev.xenon.model.whoAnswers
import dev.xenon.permissions.Allowance
import dev.xenon.permissions.PermissionsPage
import dev.xenon.permissions.allowances
import dev.xenon.shared.R
import dev.xenon.sharing.captureIntent
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : DeviceActivity() {
    private val allowing = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    // A no ends the watches waiting for the picture.
    private val capturing = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val app = application as XenonApp
        if (result.resultCode == Activity.RESULT_OK) app.share(result.data!!) else app.refuse()
        answered()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // xenon:// from the sign-in page opens over its browser tab: go back to
        // the xenon under it instead, which closes the tab.
        if (intent.data?.scheme == "xenon" && !isTaskRoot) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
            return
        }
        shown = this
        enableEdgeToEdge()
        val app = application as XenonApp
        // The splash stays only until the first screen is laid out, never for its own animation.
        var laidOut = false
        splash.setKeepOnScreenCondition { !laidOut }
        splash.setOnExitAnimationListener(::land)
        setContent {
            XenonTheme {
                Surface(Modifier.fillMaxSize()) { Screen(app) }
            }
            LaunchedEffect(Unit) { laidOut = true }
        }
    }

    // land flies the splash's mark onto the first screen's, or fades it out when that screen shows none.
    private fun land(splash: SplashScreenViewProvider) {
        // The compat library throws when Android shows the splash without an icon, as on some relaunches.
        val icon = runCatching { splash.iconView }.getOrNull()
        val target = landingSpot
        if (icon == null || target == null || icon.width == 0) {
            splash.view.animate().alpha(0f).setDuration(Look.Motion.swap.toLong()).withEndAction(splash::remove)
            return
        }
        val move = Look.Motion.move.toLong()
        val at = IntArray(2).also(icon::getLocationInWindow)
        // The mark's box fills two thirds of the splash icon.
        val scale = target.width / (icon.width * 2f / 3f)
        splash.view.background?.let { ObjectAnimator.ofInt(it, "alpha", 255, 0).setDuration(move).start() }
        icon.animate()
            .setDuration(move)
            .setInterpolator { Look.Curve.markDraw.transform(it) }
            .translationX(target.center.x - (at[0] + icon.width / 2f))
            .translationY(target.center.y - (at[1] + icon.height / 2f))
            .scaleX(scale)
            .scaleY(scale)
            .withEndAction(splash::remove)
    }

    // Android shows its capture question only over an app in front, so a
    // watcher that came while this one was away waits for it here.
    override fun onResume() {
        super.onResume()
        resumed = this
        if ((application as XenonApp).waitsForCapture) capture()
    }

    override fun onPause() {
        resumed = null
        super.onPause()
    }

    override fun onDestroy() {
        if (shown === this) shown = null
        super.onDestroy()
    }

    /** openSignIn opens a sign-in page in a browser tab over this screen, which closeSignIn closes once it's done. */
    @Suppress("DEPRECATION") // finishActivity needs the request code, which the result API keeps to itself
    fun openSignIn(url: String) {
        startActivityForResult(CustomTabsIntent.Builder().build().intent.setData(Uri.parse(url)), SIGN_IN)
    }

    // Closing the tab needs no start from the background, which Android refuses while the tab is in front.
    fun closeSignIn() = finishActivity(SIGN_IN)

    // Before Android 12 a watched picture goes to the corner when the person leaves.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && XenonApp.watching != null) enterPictureInPictureMode(PictureInPictureParams.Builder().build())
    }

    // Closing the small picture ends the watch; opening it to full size keeps it.
    override fun onPictureInPictureModeChanged(corner: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(corner, config)
        inCorner = corner
        val remote = XenonApp.controlling ?: XenonApp.watching
        if (!corner && remote != null && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) closeRemote(remote, ::call)
    }

    /** capture asks the person whether Android may let this phone's screen be watched; Presser answers it when on. */
    fun capture() {
        getSystemService(NotificationManager::class.java).cancel(Notices.ASKED)
        capturing.launch(captureIntent())
        Presser.current?.share()
    }

    /** answered goes back to what was on screen when xenon came up only to answer, as that is what is watched or controlled. */
    fun answered() {
        if (!XenonApp.broughtUp) return
        XenonApp.broughtUp = false
        moveTaskToBack(true)
    }

    // Android lets no app ask to be the assistant, so this opens the default
    // apps settings, where the person picks it.
    private fun chooseAssistant() {
        startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }

    private fun call(name: String, args: JSONObject, done: () -> Unit) {
        if (name == "pair" && !bluetoothAllowed()) {
            allowing.launch(bluetoothPermissions)
            return
        }
        val app = application as XenonApp
        XenonApp.said = null
        thread {
            try {
                app.call(name, args.toString())
                runOnUiThread(done)
            } catch (e: Exception) {
                runOnUiThread { XenonApp.said = e.message; done() } // a failed forget still forgets
            }
        }
    }

    @Composable
    private fun Screen(app: XenonApp) {
        val (error, link, name) = app.network
        val remote = XenonApp.controlling ?: XenonApp.watching
        when {
            !app.welcomed -> Welcome(app)
            !app.permissionsAsked -> PermissionsPage(allowances(app), back = null, onboarding = app::askedPermissions)
            error != null -> JoinFailed(error, app::rejoin)
            link != null -> SignIn(link)
            name == null -> Joining()
            remote != null -> RemoteScreen(remote, ::call, Modifier.fillMaxSize())
            else -> Shown(app) { Joined(app) }
        }
        Asks(app)
    }

    // Asks are the questions other devices and the model wait on.
    @Composable
    private fun Asks(app: XenonApp) {
        val device = XenonApp.controlAsked
        if (device != null) {
            val answer = { allow: Boolean ->
                app.answerControl(allow)
                answered()
            }
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.control_asked_phone, device)) },
                text = { Text(stringResource(R.string.control_asked_about)) },
                confirmButton = { TextButton({ answer(true) }) { Text(stringResource(R.string.common_allow)) } },
                dismissButton = { TextButton({ answer(false) }) { Text(stringResource(R.string.common_dont_allow)) } },
            )
        }
        if (XenonApp.screenAsked) {
            val answer = { allow: Boolean ->
                XenonApp.screenAsked = false
                if (allow) app.allowScreen()
            }
            AlertDialog(
                onDismissRequest = { answer(false) },
                title = { Text(stringResource(R.string.share_allow_phone)) },
                confirmButton = { TextButton({ answer(true) }) { Text(stringResource(R.string.common_allow)) } },
                dismissButton = { TextButton({ answer(false) }) { Text(stringResource(R.string.common_dont_allow)) } },
            )
        }
    }

    // Shown puts who controls or watches this phone above content, each with its Stop.
    @Composable
    private fun Shown(app: XenonApp, content: @Composable () -> Unit) {
        val by = XenonApp.own.controlledBy
        val watchers = XenonApp.watchers
        if (by.isEmpty() && watchers.isEmpty()) return content()
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.statusBarsPadding()) {
                    if (by.isNotEmpty()) Shown(stringResource(R.string.control_controlled_by, by), stringResource(R.string.common_stop), app::stopControl)
                    if (watchers.isNotEmpty()) {
                        val devices = ListFormatter.getInstance().format(watchers)
                        Shown(stringResource(R.string.share_showing_phone, devices), stringResource(R.string.share_stop_showing), app::stopShowing)
                    }
                }
            }
            Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) { content() }
        }
    }

    @Composable
    private fun Shown(text: String, stop: String, onStop: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onStop) { Text(stop) }
        }
    }

    @Composable
    private fun Joined(app: XenonApp) {
        var page by rememberSaveable { mutableStateOf(Page.Chat) }
        LaunchedEffect(Unit) {
            runCatching { app.accounts.load() }
            runCatching { app.loadProviderNames() }
        }
        val toChat = { page = Page.Chat }
        when (page) {
            Page.Chat -> ChatScreen(
                app.chats,
                app.gate,
                version = version(),
                answers = app.answers,
                status = app.status?.let { said(it) },
            ) { page = it }
            Page.Model -> ModelScreen(app::call, whoAnswers(app), back = toChat, Status(app.status, app.modelFailed), app::savedKey) { model ->
                app.useModel(model)
                page = Page.Chat
            }
            Page.Devices -> DevicesPage(
                app.network,
                leave = { anyway -> leave(app, anyway) },
                back = toChat,
                peerActions = { peer -> PeerActions(peer.name, ::call) },
                pairings = { Pairings(::call) },
            ) { Said() }
            Page.Permissions -> PermissionsPage(allowances(app), toChat)
        }
    }

    // Welcome is the first run: the network, then who answers, with the model page for other ways.
    @Composable
    private fun Welcome(app: XenonApp) {
        var otherWays by rememberSaveable { mutableStateOf(false) }
        if (otherWays) {
            ModelScreen(app::call, saved = null, back = { otherWays = false }) { model ->
                app.useModel(model)
                app.welcome()
            }
        } else {
            FirstRun(app) { otherWays = true }
        }
    }

    @Composable
    private fun version(): String {
        val version = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
        return stringResource(R.string.app_version, version)
    }

    @Composable
    private fun allowances(app: XenonApp): List<Allowance> {
        val context = LocalContext.current
        return remember { allowances(context, app, { app.gate.asker?.ask(it) }, ::chooseAssistant) }
    }

    private suspend fun leave(app: XenonApp, anyway: Boolean) {
        withContext(Dispatchers.IO) { app.leave(anyway) }
        app.chats.show(null)
    }

    companion object {
        /** resumed is this screen while it is in front, where Android can ask. */
        var resumed: MainActivity? = null
            private set

        /** shown is this screen while it exists, also under a sign-in tab. */
        var shown: MainActivity? = null
            private set

        private const val SIGN_IN = 1

        /** inCorner is true while a watched picture plays small over other apps. */
        var inCorner by mutableStateOf(false)
            private set
    }
}

enum class Page { Chat, Model, Devices, Permissions }
