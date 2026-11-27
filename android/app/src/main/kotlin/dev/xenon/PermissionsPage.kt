package dev.xenon

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.xenon.access.Access
import dev.xenon.access.Permission
import dev.xenon.design.Look.Space
import dev.xenon.design.PageScaffold
import dev.xenon.shared.R
import dev.xenon.tools.calendar.CalendarAccess
import dev.xenon.tools.files.filesAccess
import dev.xenon.tools.notices.NoticeListener
import dev.xenon.tools.ring.ringNeeds
import dev.xenon.tools.screen.ScreenAccess

// Allowance is one row: on says whether it's allowed now, and turnOn asks for it.
class Allowance(
    @StringRes val title: Int,
    @StringRes val about: Int,
    val on: (Context) -> Boolean,
    val turnOn: () -> Unit,
)

// One row can cover several accesses, such as reading and adding to the calendar.
private fun accesses(@StringRes title: Int, @StringRes about: Int, accesses: List<Access>, ask: (List<Access>) -> Unit) =
    Allowance(title, about, { context -> accesses.all { it.granted(context) } }) { ask(accesses) }.takeIf { accesses.isNotEmpty() }

// In the order the person most needs them.
fun allowances(context: Context, app: XenonApp, ask: (List<Access>) -> Unit, chooseAssistant: () -> Unit) = listOfNotNull(
    Allowance(R.string.permissions_assistant, R.string.permissions_assistant_about, ::isAssistant, chooseAssistant),
    accesses(R.string.permissions_accessibility, R.string.permissions_accessibility_phone, listOf(ScreenAccess), ask),
    Allowance(R.string.permissions_show_screen, R.string.permissions_show_screen_about, { app.showsScreen }, app::showScreen),
    accesses(R.string.permissions_notifications, R.string.permissions_notifications_about, notifyAccess(), ask),
    accesses(R.string.permissions_local_network, R.string.permissions_local_network_about, localNetworkAccess(), ask),
    accesses(R.string.permissions_calendar, R.string.permissions_calendar_about, CalendarAccess, ask),
    accesses(R.string.permissions_files, R.string.permissions_files_about, listOf(filesAccess(context)), ask),
    accesses(R.string.permissions_notices, R.string.permissions_notices_about, listOf(NoticeListener.access(context)), ask),
    accesses(R.string.permissions_ring, R.string.permissions_ring_about, ringNeeds(context), ask),
)

// Android only says which app is the assistant from Android 10.
fun isAssistant(context: Context) =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)

// Android 13 shows that xenon is on only once notifications are allowed.
private fun notifyAccess() =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Permission(Manifest.permission.POST_NOTIFICATIONS, "notifications")) else emptyList()

// Android 17 lets an app reach devices on its own Wi-Fi only once this is allowed.
private fun localNetworkAccess() =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) listOf(Permission(Manifest.permission.ACCESS_LOCAL_NETWORK, "your local network")) else emptyList()

// The system's own screens grant these, so the page checks again each time it
// comes back into view. A row stays when it's turned on; only its state changes.
// In onboarding it has no way back but Continue, which never waits for a row.
@Composable
fun PermissionsPage(allowances: List<Allowance>, back: (() -> Unit)?, onboarding: (() -> Unit)? = null) {
    val context = LocalContext.current
    var looked by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        looked++
        onPauseOrDispose {}
    }
    val title = stringResource(if (onboarding != null) R.string.permissions_may_use_phone else R.string.permissions_title)
    val bottomBar = @Composable {
        if (onboarding != null) {
            Button(onClick = onboarding, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.l, vertical = Space.m)) {
                Text(stringResource(R.string.common_continue))
            }
        }
    }
    PageScaffold(title, back, bottomBar) { padding ->
        LazyColumn(contentPadding = padding) {
            items(allowances) { allowance ->
                val on = remember(looked) { allowance.on(context) }
                ListItem(
                    headlineContent = { Text(stringResource(allowance.title)) },
                    supportingContent = { Text(stringResource(allowance.about)) },
                    trailingContent = {
                        if (on) {
                            Text(stringResource(R.string.common_on))
                        } else {
                            TextButton(onClick = {
                                allowance.turnOn()
                                looked++
                            }) { Text(stringResource(R.string.common_turn_on)) }
                        }
                    },
                )
            }
            item {
                Text(
                    stringResource(R.string.permissions_also),
                    Modifier.padding(horizontal = Space.l, vertical = Space.m),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
