package app.mytube.desktop.update

import app.mytube.data.UpdateInfo
import app.mytube.data.UpdateResult
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path

@Composable
fun AutoUpdateScreen(
    installedVersion: String,
    onUpdateStarted: () -> Unit
) {
    var result by remember {
        mutableStateOf<UpdateResult?>(null)
    }

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf("Checking for updates...") }

    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        result = withContext(Dispatchers.IO) {
            AutoUpdater.check(installedVersion)
        }
    }

    when (val state = result) {
        null -> {
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        UpdateResult.UpToDate -> {
            Text("MYtube-PC is up to date.")
        }

        UpdateResult.InstallerUnavailable -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Update installer unavailable") },
                text = {
                    Text(
                        "This GitHub release does not contain a " +
                        "direct .exe installer. Please try again " +
                        "when an installer is published."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            result = withContext(Dispatchers.IO) {
                                AutoUpdater.check(installedVersion)
                            }
                        }
                    }) {
                        Text("Retry")
                    }
                }
            )
        }

        is UpdateResult.Failed -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Update check failed") },
                text = { Text(state.reason) },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            result = withContext(Dispatchers.IO) {
                                AutoUpdater.check(installedVersion)
                            }
                        }
                    }) {
                        Text("Retry")
                    }
                }
            )
        }

        is UpdateResult.Available -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("MYtube-PC Update Available") },
                text = {
                    Column {
                        Text("New version: ${state.info.version}")
                        Spacer(Modifier.height(8.dp))
                        Text(state.info.releaseNotes)
                        Spacer(Modifier.height(12.dp))

                        if (downloading) {
                            LinearProgressIndicator(progress)
                            Text(message)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !downloading,
                        onClick = {
                            scope.launch {
                                downloading = true
                                try {
                                    val installer = withContext(
                                        Dispatchers.IO
                                    ) {
                                        val path = Path.of(
                                            System.getenv("LOCALAPPDATA"),
                                            "MYtube-PC",
                                            "Updates",
                                            "MYtube-PC-Update.exe"
                                        )

                                        AutoUpdater.download(
                                            state.info,
                                            path
                                        ) { done, total ->
                                            progress = if (total > 0) {
                                                done.toFloat() / total
                                            } else 0f
                                        }
                                    }

                                    message = "Installing update..."
                                    onUpdateStarted()

                                    withContext(Dispatchers.IO) {
                                        WindowsInstaller
                                            .installAndRestart(installer)
                                    }
                                } catch (e: Exception) {
                                    downloading = false
                                    message = e.message
                                        ?: "Update installation failed"
                                }
                            }
                        }
                    ) {
                        Text("Download & Install")
                    }
                }
            )
        }
    }
}
