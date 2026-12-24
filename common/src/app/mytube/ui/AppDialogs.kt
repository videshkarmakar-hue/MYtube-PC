package app.mytube.ui

import kotlinx.coroutines.delay
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
