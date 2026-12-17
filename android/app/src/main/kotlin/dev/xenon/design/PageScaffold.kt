package dev.xenon.design

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.xenon.isTv
import dev.xenon.shared.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    back: (() -> Unit)?,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    if (back != null) BackHandler(onBack = back)
    // A TV has no touch, so its first element has the focus until the remote moves it.
    val focus = LocalFocusManager.current
    if (LocalContext.current.isTv) LaunchedEffect(Unit) { focus.moveFocus(FocusDirection.Enter) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (back != null) {
                        IconButton(onClick = back) {
                            Icon(
                                painterResource(R.drawable.icon_back),
                                stringResource(R.string.common_back)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = bottomBar,
        content = content
    )
}
