package app.mytube.ui

import app.mytube.data.UpdateConfig
import app.mytube.data.UpdateInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Once ever: an invitation to the Discord server */
@Composable
internal fun DiscordDialog(app: AppState) {
    val done = { app.discord = false; app.store.settings.update { it.copy(discordAsked = true) } }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { repeat(5) { delay(120); if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect } }
    AlertDialog(
        onDismissRequest = done,
        icon = { Icon(Sym.Comment.outline, null) },
        title = { Text(tr("Join us on Discord")) },
        text = { Text(tr("MYtube has a Discord server: ask for help, report a bug, suggest a feature and hear about new versions first. It's still small, so what you say there shapes the app.")) },
        confirmButton = { TextButton(onClick = { done(); app.platform.openExternal(DISCORD) }) { Text(tr("Join")) } },
        dismissButton = { TextButton(onClick = done, modifier = Modifier.focusRequester(first)) { Text(tr("No thanks")) } },
    )
}

/** The app closed on an error last time: what ended it, to copy into a bug report */
@Composable
internal fun CrashDialog(app: AppState, report: String) {
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = { app.crash = null },
        icon = { Icon(Sym.Comment.outline, null) },
        title = { Text(tr("MYtube closed unexpectedly")) },
        text = { Text(tr("Last time MYtube closed on an error. Copy the report and paste it into a bug report on GitHub or Discord, so it can be fixed.")) },
        confirmButton = { TextButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(report)); app.crash = null; app.toast(tr("Copied")) }) { Text(tr("Copy report")) } },
        dismissButton = { TextButton(onClick = { app.crash = null }) { Text(tr("No thanks")) } },
    )
}

/**
 * Windows: a newer version of MYtube on GitHub Releases (UpdateConfig): download its installer and run it.
 * REQUIRE_UPDATE on: the dialog can't be closed without updating. ALLOW_SKIP off: no "Skip this version".
 * A release without a direct .exe is only explained here, in the app — this never opens GitHub.
 */
@Composable
internal fun UpdateDialog(app: AppState, r: UpdateInfo) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pct by remember { mutableStateOf(-1) }
    var error by remember { mutableStateOf<String?>(null) }
    val close = { if (!UpdateConfig.REQUIRE_UPDATE) app.update = null }
    AlertDialog(
        onDismissRequest = { close() },
        icon = { Icon(Sym.Download.outline, null) },
        title = { Text(tr("MYtube {v} is out").replace("{v}", r.version)) },
        text = {
            Column {
                Text(tr("You have {v}.").replace("{v}", installedVersion()))
                Text(
                    if (r.downloadUrl != null) tr("Download it and install it over this one; your library stays.")
                    else tr("Direct download isn't available for this release. This release has no direct Windows .exe installer, so MYtube can't update itself from inside the app yet."),
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (busy) LinearProgressIndicator(progress = { pct.coerceAtLeast(0) / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp)) }
            }
        },
        confirmButton = {
            if (r.downloadUrl != null) TextButton(enabled = !busy, onClick = {
                busy = true; error = null; pct = -1
                scope.launch {
                    val path = app.platform.downloadUpdate(r) { done, total ->
                        pct = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else -1
                    }
                    if (path == null) {
                        busy = false; error = tr("Couldn't download the update. Try again later.")
                    } else {
                        val result = runCatching { app.platform.installUpdate(path, r.version) }
                        if (result.isFailure) {
                            busy = false
                            error = result.exceptionOrNull()?.message ?: tr("Couldn't start the installer. Try again.")
                        } else if (!result.getOrDefault(false)) {
                            busy = false; error = tr("Couldn't start the installer. Try again.")
                        }
                    }
                }
            }) { Text(if (busy && pct >= 0) tr("Download") + " $pct%" else if (busy) tr("Download") else tr("Update now")) }
            // No direct .exe: there is nothing to download, so say so here and let the app carry on; never open GitHub.
            else TextButton(onClick = { app.update = null }) { Text(tr("Continue")) }
        },
        dismissButton = {
            Row {
                if (UpdateConfig.ALLOW_SKIP && !UpdateConfig.REQUIRE_UPDATE) TextButton(onClick = {
                    app.store.settings.update { it.copy(updateSkip = r.version) }
                    app.update = null
                }) { Text(tr("Skip this version")) }
                if (!UpdateConfig.REQUIRE_UPDATE) TextButton(onClick = { close() }) { Text(tr("Later")) }
            }
        },
    )
}

/** files picked to import: what they hold, added only on Import (a file read as the wrong kind shows here first) */
@Composable
internal fun ImportAskDialog(ask: ImportAsk) {
    AlertDialog(
        onDismissRequest = { ask.answer(false) },
        title = { Text(tr("Import")) },
        text = {
            Column {
                Text(ask.from, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp))
                for (l in ask.lines) Text(l, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp))
            }
        },
        confirmButton = { TextButton(onClick = { ask.answer(true) }) { Text(tr("Import")) } },
        dismissButton = { TextButton(onClick = { ask.answer(false) }) { Text(tr("Cancel")) } },
    )
}

/** Settings → Wellbeing: time for a break, or today's amount reached */
@Composable
internal fun ReminderDialog(app: AppState, msg: String) {
    AlertDialog(
        onDismissRequest = { app.reminder = null },
        icon = { Icon(Sym.Wellbeing.outline, null) },
        title = { Text(tr("Wellbeing")) },
        text = { Text(msg) },
        confirmButton = { TextButton(onClick = { app.reminder = null }) { Text(tr("OK")) } },
        dismissButton = { TextButton(onClick = { app.reminder = null; app.go(Screen.Stats) }) { Text(tr("Watch time")) } },
    )
}
