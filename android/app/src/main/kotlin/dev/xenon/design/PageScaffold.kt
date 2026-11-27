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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.xenon.shared.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(title: String, back: (() -> Unit)?, bottomBar: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    if (back != null) BackHandler(onBack = back)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (back != null) {
                        IconButton(onClick = back) {
                            Icon(painterResource(R.drawable.icon_back), stringResource(R.string.common_back))
                        }
                    }
                },
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}
