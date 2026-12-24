package app.mytube.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.mytube.engine.Sys
import app.mytube.data.Settings

const val KOFI_URL = "https://ko-fi.com/mytube_official"
private const val MONTH_MS = 30L * 24 * 3600 * 1000
private const val LATER_MS = 2L * 24 * 3600 * 1000

/** the first time the app opens, then once a month: a word asking for support on Ko-fi ("Don't show again" ends it) */
fun kofiDue(s: Settings): Boolean = !s.kofiNever && Sys.nowMs() - s.kofiShown > MONTH_MS

@Composable
fun KofiDialog(app: AppState, close: () -> Unit) {
    // Later (or closed): again in 2 days; supported: in a month
    fun seen(never: Boolean = false, later: Boolean = false) {
        val at = if (later) Sys.nowMs() - MONTH_MS + LATER_MS else Sys.nowMs()
        app.store.settings.update { it.copy(kofiShown = at, kofiNever = it.kofiNever || never) }
        close()
    }
    // the word is in English for every language but Korean, and English in an Arabic app still reads left to right:
    // in a mirrored dialog its full stops would swap ends (#390)
    val english = tr("Support MYtube") == "Support MYtube"
    CompositionLocalProvider(LocalLayoutDirection provides if (english) LayoutDirection.Ltr else LocalLayoutDirection.current) {
        AlertDialog(
            onDismissRequest = { seen(later = true) },
            title = { Text(tr("Support MYtube")) },
            text = { Text(tr("MYtube is free, with no ads and no tracking, made by one person. If it's useful to you, a coffee on Ko-fi keeps it going.")) },
            confirmButton = { Button(onClick = { app.platform.openExternal(KOFI_URL); seen() }) { Text(tr("Support on Ko-fi")) } },
            dismissButton = {
                TextButton(onClick = { seen(never = true) }) { Text(tr("Don't show again")) }
                TextButton(onClick = { seen(later = true) }) { Text(tr("Later")) }
            },
        )
    }
}
