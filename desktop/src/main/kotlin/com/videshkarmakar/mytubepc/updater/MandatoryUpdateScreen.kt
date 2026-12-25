package com.videshkarmakar.mytubepc.updater

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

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
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (val current = state) {
                is UpdateState.Available -> {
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
                    Text("Downloading MYtube-PC update...")

                    Spacer(Modifier.height(16.dp))

                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("$progress%")
                }

                UpdateState.Installing -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Installing update. Please wait...")
                }

                is UpdateState.DownloadUnavailable -> {
                    Text(
                        "Direct download unavailable",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        "Direct download isn't available for this release. " +
                        "Version ${current.version} has no direct Windows .exe " +
                        "installer asset, so MYtube can't update itself from " +
                        "inside the app yet. Please try again when a compatible " +
                        "release is published."
                    )

                    Spacer(Modifier.height(20.dp))

                    Button(onClick = onContinue) {
                        Text("Continue to app")
                    }
                }

                is UpdateState.Failed -> {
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

                    Spacer(Modifier.height(8.dp))

                    TextButton(onClick = onContinue) {
                        Text("Continue to app")
                    }
                }

                UpdateState.Checking -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Checking for updates...")
                }

                UpdateState.UpToDate -> {
                    Text("Your application is up to date.")
                }
            }
        }
    }
}
