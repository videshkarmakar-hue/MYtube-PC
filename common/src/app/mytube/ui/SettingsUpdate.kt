package app.mytube.ui

import app.mytube.data.Settings
import app.mytube.data.UpdateResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Settings → App Update: one quiet card — the version in use, a check (and, when there is one,
 * the update itself), and whether to keep checking by itself. Windows only (the category is
 * only offered where [Platform.canUpdate]); the state lives in [AppState] so scrolling away
 * and back keeps the result.
 */
@Composable
internal fun AppUpdateItems(app: AppState, s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val result = app.updateCheckResult
    // an update the background check found counts too, even before a manual check here
    val available = (result as? UpdateResult.Available)?.info ?: app.update
    val busy = app.updateChecking || app.updateDownloading
    val status = when {
        app.updateChecking -> tr("Checking GitHub Releases…")
        app.updateDownloading -> if (app.updateDownloadPct >= 0) tr("Downloading… {p}%").replace("{p}", "${app.updateDownloadPct}") else tr("Downloading the update…")
        available != null -> tr("Version {v} is available.").replace("{v}", available.version)
        result is UpdateResult.UpToDate -> tr("You're up to date.")
        result is UpdateResult.InstallerUnavailable -> tr("The latest release has no Windows installer yet.")
        result is UpdateResult.Failed -> tr("Couldn't check for updates.")
        else -> tr("MYtube looks here for a newer version.")
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(tr("Current version"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(status, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp))
            }
            Text(installedVersion(), style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (app.updateDownloading) {
            LinearProgressIndicator(
                progress = { if (app.updateDownloadPct >= 0) app.updateDownloadPct / 100f else 0f },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Row(Modifier.padding(start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                busy -> {
                    CircularProgressIndicator(Modifier.padding(start = 8.dp).size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (app.updateChecking) tr("Checking…") else tr("Updating…"),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                available != null -> Button(
                    onClick = { app.scope.launch { app.installAvailableUpdate(available) } },
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Icon(Sym.Download.outline, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Update to {v}").replace("{v}", available.version))
                }
                else -> TextButton(onClick = { app.scope.launch { app.checkForUpdateNow() } }) {
                    Icon(Sym.Refresh.outline, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (result == null) tr("Check for updates") else tr("Check again"))
                }
            }
        }
        if (available != null && available.releaseNotes.isNotBlank()) {
            Note(available.releaseNotes.trim())
            Spacer(Modifier.height(4.dp))
        }
        (result as? UpdateResult.Failed)?.let { f ->
            Text(f.reason, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
        }
        app.updateActionError?.let { e ->
            Text(e, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
        }
        Toggle(tr("Check automatically"), tr("Look for a new version in the background"), s.updateAutoCheck) { b ->
            set { it.copy(updateAutoCheck = b) }
        }
    }
}
