package com.videshkarmakar.mytube.updater

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AutoUpdateScreen(
    onUpdated: () -> Unit = {}
) {
    var result by remember {
        mutableStateOf<UpdateResult?>(null)
    }

    var downloading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun checkUpdate() {
        result = null
        error = null

        result = withContext(Dispatchers.IO) {
            GitHubAutoUpdater.checkForUpdate().get()
        }
    }

    LaunchedEffect(Unit) {
        try {
            checkUpdate()
        } catch (e: Exception) {
            error = e.message ?: "Update check failed"
        }
    }

    LaunchedEffect(result) {
        if (result is UpdateResult.UpToDate) {
            onUpdated()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {

            Text(
                text = "MYtube PC",
                style = MaterialTheme.typography.headlineLarge
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "APPLICATION UPDATE",
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(Modifier.height(24.dp))

            when {
                downloading -> {
                    CircularProgressIndicator()

                    Spacer(Modifier.height(16.dp))

                    Text("Downloading and verifying update...")
                }

                error != null -> {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error
                    )

                    Spacer(Modifier.height(16.dp))

                    Button(onClick = {
                        result = null
                        error = null
                    }) {
                        Text("Retry")
                    }

                    LaunchedEffect(error) {
                        try {
                            checkUpdate()
                        } catch (e: Exception) {
                            error = e.message ?: "Update check failed"
                        }
                    }
                }

                result == null -> {
                    CircularProgressIndicator()
                    Text("Checking GitHub releases...")
                }

                result is UpdateResult.UpToDate -> {
                    Text("Your application is up to date.")

                    Spacer(Modifier.height(12.dp))

                    Text("Version ${GitHubAutoUpdater.CURRENT_VERSION}")
                }

                result is UpdateResult.MissingExe -> {
                    Text(
                        "DIRECT DOWNLOAD NOT AVAILABLE",
                        color = MaterialTheme.colorScheme.error
                    )

                    Spacer(Modifier.height(12.dp))

                    Text(
                        "The latest GitHub release does not contain " +
                        "a direct Windows .exe installer. " +
                        "Please try again after an installer is published."
                    )

                    Spacer(Modifier.height(20.dp))

                    Button(onClick = {
                        result = null
                    }) {
                        Text("Check Again")
                    }
                }

                result is UpdateResult.Available -> {
                    val release =
                        (result as UpdateResult.Available).release

                    Text("A new update is available!")

                    Spacer(Modifier.height(12.dp))

                    Text("New version: ${release.version}")

                    Spacer(Modifier.height(20.dp))

                    Button(
                        enabled = !downloading,
                        onClick = {
                            downloading = true
                            error = null

                            kotlinx.coroutines.MainScope().launch {
                                try {
                                    val installer = withContext(
                                        Dispatchers.IO
                                    ) {
                                        GitHubAutoUpdater.download(release)
                                    }

                                    WindowsUpdateInstaller
                                        .installAndRestart(installer)

                                } catch (e: Exception) {
                                    error = e.message
                                        ?: "Installation failed"
                                    downloading = false
                                }
                            }
                        }
                    ) {
                        Text("Download & Install Update")
                    }
                }

                result is UpdateResult.Failed -> {
                    Text(
                        (result as UpdateResult.Failed).reason,
                        color = MaterialTheme.colorScheme.error
                    )

                    Spacer(Modifier.height(16.dp))

                    Button(onClick = {
                        result = null
                    }) {
                        Text("Retry")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                "Powered by GitHub Releases",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
