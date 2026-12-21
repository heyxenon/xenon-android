package dev.xenon

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.lifecycle.Lifecycle
import dev.xenon.accessibility.Presser
import dev.xenon.chat.ChatScreen
import dev.xenon.design.Look
import dev.xenon.design.XenonTheme
import dev.xenon.design.landingSpot
import dev.xenon.design.said
import dev.xenon.devices.DevicesPage
import dev.xenon.devices.Pairings
import dev.xenon.devices.PeerActions
import dev.xenon.devices.Shown
import dev.xenon.firstrun.AiNotice
import dev.xenon.firstrun.JoinByCode
import dev.xenon.firstrun.JoinFailed
import dev.xenon.firstrun.Joining
import dev.xenon.firstrun.SignIn
import dev.xenon.general.GeneralPage
import dev.xenon.general.LicencesPage
import dev.xenon.model.ModelPage
import dev.xenon.model.choose
import dev.xenon.model.hereInstead
import dev.xenon.permissions.Allowance
import dev.xenon.permissions.PermissionsPage
import dev.xenon.permissions.allowances
import dev.xenon.plugins.PluginsPage
import dev.xenon.shared.R
import dev.xenon.sharing.captureIntent
import dev.xenon.voice.TeachPage
import dev.xenon.voice.VoiceService
import dev.xenon.watch.WatchView
import dev.xenon.watch.closeWatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : DeviceActivity() {
    // A no ends the watches waiting for the picture.
    private val capturing =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val app = application as XenonApp
            val grant = result.data
            if (result.resultCode == Activity.RESULT_OK &&
                grant != null
            ) {
                app.share(grant)
            } else {
                app.refuse()
            }
            answered()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // The build's link from the sign-in page opens over its browser tab: go
        // back to the xenon under it instead, which closes the tab.
        if (intent.data?.scheme == BuildConfig.SCHEME && !isTaskRoot) {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            )
            finish()
            return
        }
        shown = this
        enableEdgeToEdge()
        val app = application as XenonApp
        talkFrom(intent)
        // The splash stays only until the first screen is laid out, never for its own animation.
        var laidOut = false
        splash.setKeepOnScreenCondition { !laidOut }
        splash.setOnExitAnimationListener(::land)
        setContent {
            XenonTheme {
                Surface(Modifier.fillMaxSize()) { Screen(app) }
                app.question?.let { QuestionDialog(it) }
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
            splash.view.animate().alpha(0f).setDuration(Look.Motion.swap.toLong()).withEndAction(
                splash::remove
            )
            return
        }
        val move = Look.Motion.move.toLong()
        val at = IntArray(2).also(icon::getLocationInWindow)
        // The mark's box fills two thirds of the splash icon.
        val scale = target.width / (icon.width * 2f / 3f)
        splash.view.background?.let {
            ObjectAnimator.ofInt(it, "alpha", 255, 0).setDuration(move).start()
        }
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
    // The mic too: Android lets xenon take it in the background only once it was in front.
    override fun onResume() {
        super.onResume()
        resumed = this
        if ((application as XenonApp).waitsForCapture) capture()
        (application as XenonApp).voice.listen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        talkFrom(intent)
    }

    // A tap on the listening notice opens the chat talking.
    private fun talkFrom(intent: Intent) {
        if (intent.action == VoiceService.TALK) (application as XenonApp).voice.talk(true)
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
    // finishActivity needs the request code, which the result API keeps to itself
    @Suppress("DEPRECATION")
    fun openSignIn(url: String) {
        startActivityForResult(
            CustomTabsIntent.Builder().build().intent.setData(Uri.parse(url)),
            SIGN_IN
        )
    }

    // Closing the tab needs no start from the background, which Android refuses while the tab is in front.
    fun closeSignIn() = finishActivity(SIGN_IN)

    // Before Android 12 a watched picture goes to the corner when the person leaves.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && XenonApp.watching != null) toCorner()
    }

    // Closing the small picture ends the watch; opening it to full size keeps it.
    override fun onPictureInPictureModeChanged(corner: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(corner, config)
        inCorner = corner
        val remote = XenonApp.controlling ?: XenonApp.watching
        if (!corner && remote != null &&
            !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        ) {
            closeWatch(remote, ::call)
        }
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
        // Leaving xenon puts a watch in the corner, so that is where it was.
        if (XenonApp.watching != null && toCorner()) return
        moveTaskToBack(true)
    }

    // Android lets no app ask to be the assistant, so this opens the default
    // apps settings, where the person picks it.
    private fun chooseAssistant() {
        startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }

    private fun call(name: String, args: JSONObject, done: () -> Unit) {
        val app = application as XenonApp
        XenonApp.said = null
        callAsync {
            try {
                app.call(name, args.toString())
                onUi(done)
            } catch (e: Exception) {
                onUi {
                    XenonApp.said = e.message
                    done()
                }
            }
        }
    }

    // onUi runs work on the main thread unless the screen is already gone.
    private fun onUi(work: () -> Unit) {
        if (!isDestroyed) runOnUiThread(work)
    }

    @Composable
    private fun Screen(app: XenonApp) {
        val network = app.network
        val error = network.error
        val link = network.link
        val code = network.code
        val remote = XenonApp.controlling ?: XenonApp.watching
        // Kept here, so closing another device's screen goes back to the page it was opened from.
        var page by rememberSaveable { mutableStateOf(Page.Chat) }
        // The first run joins, then asks who answers, says where what is asked goes, then asks what xenon may use.
        // Teaching xenon the person's voice shows over the rest.
        when {
            error != null -> JoinFailed(error, app::rejoin)

            link != null -> SignIn(link)

            code != null -> JoinByCode(code)

            network.name == null -> Joining()

            // A TV doesn't think, so it picks no model.
            !app.welcomed && !isTv -> ModelPage(app, back = null, onboarding = app::welcome)

            !app.agreedToAi && !isTv -> AiNotice(app)

            !app.permissionsAsked -> PermissionsPage(
                allowances(app),
                back = null,
                onboarding = app::askedPermissions
            )

            app.voice.lesson != null -> TeachPage(app.voice)

            remote != null -> WatchView(remote, ::call, Modifier.fillMaxSize())

            isTv -> Shown(app) {
                if (page == Page.Licences) {
                    LicencesPage { page = Page.Chat }
                } else {
                    Devices(app, back = null) { page = Page.Licences }
                }
            }

            else -> Shown(app) { Joined(app, page) { page = it } }
        }
    }

    @Composable
    private fun Joined(app: XenonApp, page: Page, open: (Page) -> Unit) {
        LaunchedEffect(Unit) {
            runCatching { app.accounts.load() }
            runCatching { app.sources.load() } // the chat's Start shows for a model on this phone
        }
        val toChat = { open(Page.Chat) }
        when (page) {
            Page.Chat -> ChatScreen(
                app.chats,
                app.gate,
                version = version(),
                answers = app.answers,
                status = app.status?.let { said(it) },
                open = open,
                local = app.local,
                runModel = app::runModel,
                useHere = hereInstead(app)?.let { source -> suspend { choose(app, source) } },
                voice = app.voice
            )

            Page.Model -> ModelPage(app, back = toChat)

            Page.Devices -> Devices(app, back = toChat)

            Page.Permissions -> PermissionsPage(allowances(app), toChat)

            Page.Plugins -> PluginsPage(
                app.plugins,
                app.chats,
                { app.network.labelOf(it) },
                toChat,
                openPermissions = { open(Page.Permissions) }
            )

            Page.General -> GeneralPage(toChat) { open(Page.Licences) }

            Page.Licences -> LicencesPage { open(Page.General) }
        }
    }

    // A TV has no General page, so its Devices page opens the licences.
    @Composable
    private fun Devices(app: XenonApp, back: (() -> Unit)?, licences: (() -> Unit)? = null) {
        DevicesPage(
            app.network,
            leave = { anyway -> leave(app, anyway) },
            deleteAccount = { withContext(Dispatchers.IO) { app.deleteAccount() } },
            add = { code ->
                withContext(Dispatchers.IO) {
                    app.call("devices.add", JSONObject().put("code", code).toString())
                }
            },
            back = back,
            peerActions = { peer -> PeerActions(peer, ::call) },
            remove = { peer -> call("devices.remove", JSONObject().put("device", peer.name)) {} },
            pairings = { if (!isTv) Pairings() },
            licences = licences
        )
    }

    @Composable
    private fun version(): String {
        val version =
            remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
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

enum class Page { Chat, Model, Devices, Permissions, Plugins, General, Licences }

// toCorner puts the watch in a small picture; Android 7 TVs have no picture in picture.
fun Activity.toCorner() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
    enterPictureInPictureMode(PictureInPictureParams.Builder().build())
