package dev.xenon.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.xenon.BACKGROUND_LOCATION
import dev.xenon.SHARES_USAGE
import dev.xenon.XenonApp
import dev.xenon.access.Access
import dev.xenon.access.Permission
import dev.xenon.access.Setting
import dev.xenon.accessibility.presserAllowance
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.design.XenonTheme
import dev.xenon.design.focusRing
import dev.xenon.filesAccess
import dev.xenon.isTv
import dev.xenon.plugins.allowAppSignals
import dev.xenon.plugins.appSignalsOn
import dev.xenon.shared.R
import dev.xenon.tools.calendar.CalendarAccess
import dev.xenon.tools.notices.NoticeListener
import dev.xenon.tools.ring.ringNeeds
import org.json.JSONObject

// Allowance is one row: on says whether it's allowed now, and turnOn asks for it.
// A row the person may also turn off has turnOff, and shows a switch with about under its name.
class Allowance(
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    val on: (Context) -> Boolean,
    val turnOff: (() -> Unit)? = null,
    @StringRes val about: Int? = null,
    val turnOn: () -> Unit
)

// One row can cover several accesses, such as reading and adding to the calendar.
private fun accesses(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    accesses: List<Access>,
    ask: (List<Access>) -> Unit
) = Allowance(icon, title, { context ->
    accesses.all {
        it.granted(context)
    }
}) { ask(accesses) }.takeIf { accesses.isNotEmpty() }

// In the order the person most needs them. A TV's tools only read and press on its screen.
fun allowances(
    context: Context,
    app: XenonApp,
    ask: (List<Access>) -> Unit,
    chooseAssistant: () -> Unit
) = if (context.isTv) {
    listOfNotNull(presserAllowance(context, ask))
} else {
    listOfNotNull(
        Allowance(
            R.drawable.icon_assistant,
            R.string.permissions_assistant,
            ::isAssistant,
            turnOn = chooseAssistant
        ),
        presserAllowance(context, ask),
        accesses(
            R.drawable.icon_notifications,
            R.string.permissions_notifications,
            notifyAccess(),
            ask
        ),
        accesses(
            R.drawable.icon_devices,
            R.string.permissions_local_network,
            localNetworkAccess(),
            ask
        ),
        accesses(R.drawable.icon_permissions, R.string.permissions_calendar, CalendarAccess, ask),
        accesses(
            R.drawable.icon_permissions,
            R.string.permissions_files,
            listOfNotNull(filesAccess(context)),
            ask
        ),
        accesses(
            R.drawable.icon_notifications,
            R.string.permissions_notices,
            listOf(NoticeListener.access(context)),
            ask
        ),
        accesses(R.drawable.icon_phone, R.string.permissions_ring, ringNeeds(context), ask),
        locationAllowance(context, app, ask),
        accesses(
            R.drawable.icon_devices,
            R.string.permissions_nearby_devices,
            nearbyDevices(),
            ask
        ),
        accesses(
            R.drawable.icon_plugins,
            R.string.permissions_exact_alarms,
            exactAlarms(context),
            ask
        ),
        Allowance(
            R.drawable.icon_plugins,
            R.string.permissions_app_signals,
            { it.appSignalsOn() },
            turnOff = { context.allowAppSignals(false) },
            about = R.string.permissions_app_signals_about
        ) { context.allowAppSignals(true) },
        if (SHARES_USAGE) {
            Allowance(
                R.drawable.icon_permissions,
                R.string.permissions_share_usage,
                { app.sharesUsage() },
                turnOff = { app.shareUsage(false) },
                about = R.string.permissions_share_usage_about
            ) { app.shareUsage(true) }
        } else {
            null
        }
    )
}

// Go keeps the choice, so every start of xenon on this phone hears it.
private fun XenonApp.sharesUsage() =
    runCatching { JSONObject(call("usage", "{}")).getBoolean("share") }.getOrDefault(false)

private fun XenonApp.shareUsage(on: Boolean) {
    runCatching { call("usage.share", JSONObject().put("on", on).toString()) }
}

// Location in use comes first, then location all the time after the person
// reads why, as Android 11 and later ask for it on its own. The play build
// asks for all the time only once a place plugin here waits for it.
private fun locationAllowance(
    context: Context,
    app: XenonApp,
    ask: (List<Access>) -> Unit
): Allowance {
    val always = BACKGROUND_LOCATION || app.wantsPlaces
    val needs = locationNeeds(always)
    val inUse = locationNeeds(always = false)
    return Allowance(
        R.drawable.icon_permissions,
        if (always) R.string.permissions_location_always else R.string.permissions_location,
        { needs.all { access -> access.granted(it) } }
    ) {
        if (!inUse.all { it.granted(context) }) return@Allowance ask(inUse)
        context.startActivity(
            Disclosure.asking(
                context,
                R.string.permissions_location_always_disclosure,
                listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            )
        )
    }
}

// locationNeeds is location in use, and all the time too when always: place
// plugins need it while xenon is in the background, a permission of its own
// from Android 10.
fun locationNeeds(always: Boolean = BACKGROUND_LOCATION) = listOfNotNull(
    Permission(
        Manifest.permission.ACCESS_FINE_LOCATION,
        R.string.access_your_location,
        R.string.access_needs_location
    ),
    Permission(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        R.string.access_your_location,
        R.string.access_needs_location
    ),
    if (always && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Permission(
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            R.string.access_your_location_always,
            R.string.access_needs_location
        )
    } else {
        null
    }
)

// Android 12 and later name Bluetooth devices only with Nearby devices allowed.
fun nearbyDevices() = if (Build.VERSION.SDK_INT >=
    Build.VERSION_CODES.S
) {
    listOf(
        Permission(Manifest.permission.BLUETOOTH_CONNECT, R.string.access_nearby_devices)
    )
} else {
    emptyList()
}

// Android 12 and later ring an app's alarms on time only with Alarms & reminders allowed, which plugins' schedules need.
fun exactAlarms(context: Context): List<Access> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
    val screen =
        Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.fromParts("package", context.packageName, null)
        )
    return listOf(
        Setting(screen, R.string.access_exact_alarms) {
            it.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        }
    )
}

// Android only says which app is the assistant from Android 10.
fun isAssistant(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
    context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)

// Android 13 shows that xenon is on only once notifications are allowed.
private fun notifyAccess() = if (Build.VERSION.SDK_INT >=
    Build.VERSION_CODES.TIRAMISU
) {
    listOf(
        Permission(Manifest.permission.POST_NOTIFICATIONS, R.string.access_notifications)
    )
} else {
    emptyList()
}

// Android 17 lets an app reach devices on its own Wi-Fi only once this is allowed.
private fun localNetworkAccess() = if (Build.VERSION.SDK_INT >=
    Build.VERSION_CODES.CINNAMON_BUN
) {
    listOf(
        Permission(
            Manifest.permission.ACCESS_LOCAL_NETWORK,
            R.string.access_your_local_network
        )
    )
} else {
    emptyList()
}

// The system's own screens grant these, so the page checks again each time it
// comes back into view. A row stays when it's turned on; only its state changes.
// In onboarding it has no way back but Continue, which never waits for a row.
@Composable
fun PermissionsPage(
    allowances: List<Allowance>,
    back: (() -> Unit)?,
    onboarding: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var looked by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        looked++
        onPauseOrDispose {}
    }
    val title =
        stringResource(
            if (onboarding !=
                null
            ) {
                R.string.permissions_may_use_phone
            } else {
                R.string.permissions_title
            }
        )
    val bottomBar = @Composable {
        if (onboarding != null) {
            Button(
                onClick = onboarding,
                Modifier.fillMaxWidth().navigationBarsPadding().padding(
                    horizontal = Space.l,
                    vertical = Space.m
                ).focusRing()
            ) {
                Text(stringResource(R.string.common_continue))
            }
        }
    }
    PageScaffold(title, back, bottomBar) { padding ->
        LazyColumn(contentPadding = padding) {
            items(allowances) { allowance ->
                // Read on each look, and as the app's state changes.
                val on = looked.let { allowance.on(context) }
                AllowanceRow(allowance, on, changed = { looked++ }) {
                    if (allowance.turnOff != null) {
                        Switch(on, onCheckedChange = null)
                    } else if (on) {
                        Icon(
                            painterResource(R.drawable.icon_check),
                            null,
                            tint = XenonTheme.colors.ok
                        )
                    }
                }
            }
        }
    }
}

// A row is its icon and name. One still to turn on stands out in the accent
// colour and turns on when tapped; one with a switch turns on and off, and
// changed reads it again, as no other screen comes between.
@Composable
private fun AllowanceRow(
    allowance: Allowance,
    on: Boolean,
    changed: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val turnOff = allowance.turnOff
    val ask = !on && turnOff == null
    val colors = MaterialTheme.colorScheme
    val tap = when {
        turnOff != null -> Modifier.toggleable(on, role = Role.Switch) { turnOn ->
            if (turnOn) allowance.turnOn() else turnOff()
            changed()
        }

        ask -> Modifier.clickable(onClick = allowance.turnOn)

        else -> Modifier
    }
    ListItem(
        headlineContent = { Text(stringResource(allowance.title)) },
        Modifier.padding(horizontal = Space.s, vertical = Space.xs).clip(
            MaterialTheme.shapes.medium
        ).then(tap),
        supportingContent = allowance.about?.let { about -> { Text(stringResource(about)) } },
        leadingContent = {
            Icon(
                painterResource(allowance.icon),
                null,
                tint = if (ask) colors.primary else colors.onSurfaceVariant
            )
        },
        trailingContent = trailing,
        colors = if (ask) {
            ListItemDefaults.colors(
                containerColor = colors.primaryContainer,
                headlineColor = colors.onPrimaryContainer,
                supportingColor = colors.onPrimaryContainer
            )
        } else {
            ListItemDefaults.colors()
        }
    )
}
