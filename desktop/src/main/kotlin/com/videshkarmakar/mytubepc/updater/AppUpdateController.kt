package com.videshkarmakar.mytubepc.updater

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AppUpdateController(
    currentVersion: String,
    normalApplication: @Composable () -> Unit
) {
    val manager = remember {
        GitHubUpdateManager(currentVersion)
    }

    var updateState by remember {
        mutableStateOf<UpdateState>(UpdateState.Checking)
    }

    LaunchedEffect(Unit) {
        updateState = manager.checkForUpdate()
    }

    when (val state = updateState) {
        UpdateState.Checking -> {
            CircularProgressIndicator()
        }

        UpdateState.UpToDate -> {
            normalApplication()
        }

        is UpdateState.Available,
        is UpdateState.DownloadUnavailable,
        is UpdateState.Failed -> {
            MandatoryUpdateScreen(
                manager = manager,
                initialState = state
            )
        }

        else -> {
            MandatoryUpdateScreen(
                manager = manager,
                initialState = state
            )
        }
    }
}
