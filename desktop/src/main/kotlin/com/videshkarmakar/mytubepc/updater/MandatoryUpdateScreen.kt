package com.videshkarmakar.mytubepc.updater

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The in-app update and install wizard screen for Windows.
 *
 * Required resource: `desktop/src/main/resources/icon.png`.
 * This screen uses it on every state so the wizard always shows the current app mark,
 * not the system installer or a generic progress icon.
 */

@Composable
fun MandatoryUpdateScreen(
    manager: GitHubUpdateManager,
    initialState: UpdateState,
    onInstalled: () -> Unit = {},
    onContinue: () -> Unit = {},
    dark: Boolean = true,
    motion: Int = 0
) {
    var state by remember { mutableStateOf(initialState) }
    var progress by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialState) {
        val available = initialState as? UpdateState.Available
            ?: return@LaunchedEffect

        try {
            state = UpdateState.Downloading

            val installer = manager.downloadUpdate(
                available.release
            ) {
                progress = it
            }

            state = UpdateState.Installing

            manager.installUpdate(installer)

        } catch (e: Exception) {
            state = UpdateState.Failed(
                e.message ?: "Automatic update failed."
            )
        }
    }

    if (state is UpdateState.Checking) {
        CheckingSplash(dark = dark, motion = motion)
        return
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (val current = state) {
                is UpdateState.Available -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painterResource("icon.png"),
                            contentDescription = null,
                            Modifier.size(96.dp).clip(RoundedCornerShape(22.dp))
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                    Text(
                        "MYtube-PC Update Required",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("New version: ${current.release.version}")
                    Spacer(Modifier.height(12.dp))
                    Text(current.release.releaseNotes)
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    state = UpdateState.Downloading

                                    val installer = manager.downloadUpdate(
                                        current.release
                                    ) {
                                        progress = it
                                    }

                                    state = UpdateState.Installing

                                    manager.installUpdate(installer)
                                } catch (e: Exception) {
                                    state = UpdateState.Failed(
                                        e.message ?: "Installation failed."
                                    )
                                }
                            }
                        }
                    ) {
                        Text("Download & Install Update")
                    }
                }

                UpdateState.Downloading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painterResource("icon.png"),
                            contentDescription = null,
                            Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Text("Downloading MYtube-PC update...")
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("$progress%")
                }

                UpdateState.Installing -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painterResource("icon.png"),
                            contentDescription = null,
                            Modifier.size(96.dp).clip(RoundedCornerShape(22.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Text("Installing update. Please wait...")
                }

                is UpdateState.DownloadUnavailable -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painterResource("icon.png"),
                            contentDescription = null,
                            Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                    Text(
                        "Direct download unavailable for this release.",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Version ${current.version} has no direct " +
                        ".exe download asset. Please try again when " +
                        "a compatible release is published."
                    )
                }

                is UpdateState.Failed -> {
                    Image(
                        painterResource("icon.png"),
                        contentDescription = null,
                        Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Update Error")
                    Spacer(Modifier.height(12.dp))
                    Text(current.message)
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                state = manager.checkForUpdate()
                            }
                        }
                    ) {
                        Text("Retry")
                    }
                }

                UpdateState.Checking -> {
                    Text("Checking for updates...")
                }

                UpdateState.UpToDate -> {
                    Image(
                        painterResource("icon.png"),
                        contentDescription = null,
                        Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Your application is up to date.")
                }
            }
        }
    }
}
