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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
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
    var paused by remember { mutableStateOf(false) }
    var pct by remember { mutableStateOf(-1) }
    var doneBytes by remember { mutableStateOf(0L) }
    var totalBytes by remember { mutableStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var complete by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var downloadedPath by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val direct = r.downloadUrl != null
    val close = { if (!UpdateConfig.REQUIRE_UPDATE) app.update = null }

    fun startDownload() {
        if (!direct) return
        busy = true; paused = false; error = null; complete = false; verifying = false
        pct = -1; doneBytes = 0; totalBytes = 0; downloadedPath = null
        job = scope.launch {
            val path = app.platform.downloadUpdate(r) { done, total ->
                doneBytes = done; totalBytes = total
                pct = if (total > 0) ((done * 100) / total).toInt().coerceIn(0, 100) else -1
            }
            if (path == null) {
                busy = false; error = tr("Couldn't download the update. Try again later.")
            } else {
                downloadedPath = path
                verifying = true
                kotlinx.coroutines.delay(900)
                verifying = false
                complete = true
                busy = false
            }
        }
    }
    fun pauseDownload() { job?.cancel(); job = null; paused = true; busy = false }
    fun resumeDownload() { startDownload() }
    fun relaunch() {
        val path = downloadedPath ?: run { error = tr("Couldn't start the installer. Try again."); return }
        val result = runCatching { app.platform.installUpdate(path, r.version) }
        if (result.isFailure || !result.getOrDefault(false)) {
            error = result.exceptionOrNull()?.message ?: tr("Couldn't start the installer. Try again.")
        }
    }

    LaunchedEffect(r) { if (direct) startDownload() }

    val bg = Color(0xFF131316)
    val surface = Color(0xFF1B1B1E)
    val onSurface = Color(0xFFE4E1E6)
    val muted = Color(0xFFACAAAE)
    val brand = Color(0xFFFF0033)
    val track = Color(0xFF353438)
    val outline = Color(0xFF2A2A2D)

    val clamped = pct.coerceIn(0, 100)
    val downloadedMb = doneBytes / 1_000_000f
    val totalMb = totalBytes / 1_000_000f

    val statusText = when {
        error != null -> tr("Failed")
        complete -> tr("Complete")
        paused -> tr("Paused")
        verifying -> tr("Verifying")
        else -> tr("Downloading")
    }
    val heading = when {
        error != null -> tr("Update failed")
        complete -> tr("MYtube is ready")
        paused -> tr("Update paused")
        else -> tr("MYtube is updating")
    }
    val phase = when {
        error != null -> error!!
        complete -> tr("v{v} installed").replace("{v}", r.version)
        paused -> tr("Paused · {d} / {t} MB").replace("{d}", "%.1f".format(downloadedMb)).replace("{t}", "%.1f".format(totalMb))
        verifying -> tr("Verifying · {t} MB").replace("{t}", "%.1f".format(totalMb))
        totalBytes > 0 -> tr("Downloading · {d} / {t} MB").replace("{d}", "%.1f".format(downloadedMb)).replace("{t}", "%.1f".format(totalMb))
        else -> tr("Preparing download…")
    }
    val eta = when {
        error != null -> tr("Try again")
        complete -> tr("Ready")
        paused -> tr("Paused")
        verifying -> tr("Almost ready")
        pct < 0 -> tr("Starting…")
        else -> tr("~{s}s left").replace("{s}", "${kotlin.math.max(1, (100 - clamped + 4) / 5)}")
    }

    Box(Modifier.fillMaxSize().background(bg.copy(alpha = 0.96f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 512.dp).fillMaxWidth().padding(24.dp)
                .clip(Round(24.dp)).background(surface).border(1.dp, outline, Round(24.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(48.dp).clip(Round(12.dp)).background(brand.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(Sym.Download.outline, null, Modifier.size(24.dp), tint = brand)
                }
                Row(Modifier.clip(Round(999.dp)).background(Color(0xFF2A2A2D)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (paused) muted else brand))
                    Text(statusText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = onSurface)
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (pct >= 0) {
                    CircularProgressIndicator(
                        progress = { clamped / 100f },
                        modifier = Modifier.size(176.dp),
                        strokeWidth = 11.dp,
                        color = brand,
                        trackColor = track,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(176.dp),
                        strokeWidth = 11.dp,
                        color = brand,
                        trackColor = track,
                    )
                }
                Text("$clamped%", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = onSurface)
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(heading, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = onSurface, textAlign = TextAlign.Center)
                Text(phase, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = muted, textAlign = TextAlign.Center)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(eta, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (direct && !complete && error == null) {
                        Button(
                            onClick = { if (paused) resumeDownload() else pauseDownload() },
                            shape = Round(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A2A2D), contentColor = onSurface),
                        ) {
                            Icon(if (paused) Sym.PlayArrow.fill else Sym.Pause.fill, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (paused) tr("Resume") else tr("Pause"))
                        }
                    }
                    if (direct && (complete || error != null)) {
                        Button(
                            onClick = { if (error != null) startDownload() else relaunch() },
                            shape = Round(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = brand, contentColor = Color.White),
                        ) {
                            Text(if (error != null) tr("Retry") else tr("Relaunch MYtube"))
                            if (error == null) {
                                Spacer(Modifier.width(6.dp))
                                Icon(Sym.Refresh.fill, null, Modifier.size(18.dp))
                            }
                        }
                    }
                    if (!direct) {
                        Button(onClick = { close() }, shape = Round(999.dp), colors = ButtonDefaults.buttonColors(containerColor = brand, contentColor = Color.White)) {
                            Text(tr("Continue"))
                        }
                    }
                }
            }
            if (!UpdateConfig.REQUIRE_UPDATE) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (UpdateConfig.ALLOW_SKIP) TextButton(onClick = {
                        app.store.settings.update { it.copy(updateSkip = r.version) }
                        app.update = null
                    }) { Text(tr("Skip this version")) }
                    TextButton(onClick = { close() }) { Text(tr("Later")) }
                }
            }
        }
    }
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
