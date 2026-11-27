package dev.xenon

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import dev.xenon.design.PageScaffold
import dev.xenon.design.Space
import dev.xenon.shared.R
import dev.xenon.tools.calendar.CalendarAccess
import dev.xenon.tools.files.filesAccess
import dev.xenon.tools.notices.NoticeListener
import dev.xenon.tools.ring.ringNeeds
import dev.xenon.tools.screen.ScreenAccess

// One row can cover several accesses, such as reading and adding to the calendar.
class Allowance(@StringRes val title: Int, @StringRes val about: Int, val accesses: List<Access>)

fun allowances(context: Context) = listOf(
    Allowance(R.string.permission_screen, R.string.permission_screen_about, listOf(ScreenAccess)),
    Allowance(R.string.permission_calendar, R.string.permission_calendar_about, CalendarAccess),
    Allowance(R.string.permission_files, R.string.permission_files_about, listOf(filesAccess(context))),
    Allowance(R.string.permission_notices, R.string.permission_notices_about, listOf(NoticeListener.access(context))),
    Allowance(R.string.permission_ring, R.string.permission_ring_about, ringNeeds(context)),
).filter { it.accesses.isNotEmpty() }

// The system's own screens grant these, so the page checks again each time it comes back into view.
@Composable
fun PermissionsPage(ask: (List<Access>) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val allowances = remember { allowances(context) }
    var looked by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        looked++
        onPauseOrDispose {}
    }
    PageScaffold(stringResource(R.string.permissions_title), back) { padding ->
        LazyColumn(contentPadding = padding) {
            items(allowances) { allowance ->
                val on = remember(looked) { allowance.accesses.all { it.granted(context) } }
                ListItem(
                    headlineContent = { Text(stringResource(allowance.title)) },
                    supportingContent = { Text(stringResource(allowance.about)) },
                    trailingContent = {
                        if (on) {
                            Text(stringResource(R.string.permission_on))
                        } else {
                            TextButton(onClick = { ask(allowance.accesses) }) { Text(stringResource(R.string.permission_turn_on)) }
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
