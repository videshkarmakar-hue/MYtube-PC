package com.videshkarmakar.mytubepc.updater

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mytube.ui.Sym
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The in-app update and install wizard screen for Windows: the Material 3 "Automatically
 * Update" surface (version pill, auto-update switch, progress card, pause / restart actions).
 *
 * The download starts on its own, can be paused and resumed (the installer's `.part` file keeps
 * the bytes already downloaded), and once complete the user restarts into the update with the
 * primary button. Installer handoff stays in-app through [GitHubUpdateManager.installUpdate].
 */

private object UpdatePalette {
    val bg = Color(0xFF131316)
    val card = Color(0xFF1B1B1E)
    val surface = Color(0xFF1F1F22)
    val high = Color(0xFF2A2A2D)
    val highest = Color(0xFF353438)
    val onSurface = Color(0xFFE4E1E6)
    val muted = Color(0xFFACAAAE)
    val brand = Color(0xFFFF0033)
    val outline = Color(0xFF2A2A2D)

    val scheme = darkColorScheme(
        primary = brand,
        onPrimary = Color.White,
        background = bg,
        onBackground = onSurface,
        surface = bg,
        onSurface = onSurface,
        onSurfaceVariant = muted,
        surfaceContainerLowest = Color(0xFF0E0E11),
        surfaceContainerLow = card,
        surfaceContainer = surface,
        surfaceContainerHigh = high,
        surfaceContainerHighest = highest,
        outline = high,
        outlineVariant = outline,
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
    )
}

private sealed interface UpdateUiState {
    data class Downloading(val done: Long = 0L, val total: Long = 0L) : UpdateUiState
    data class Paused(val done: Long, val total: Long) : UpdateUiState
    data class Ready(val installer: File) : UpdateUiState
    data class Installing(val installer: File) : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
    data class DownloadUnavailable(val version: String) : UpdateUiState
    data object Checking : UpdateUiState
}

private fun versionTag(value: String): String =
    if (value.startsWith("v", ignoreCase = true)) value else "v$value"

private fun formatMb(bytes: Long): String =
    String.format(Locale.US, "%.1f", bytes / 1_000_000f)

private fun formatEta(seconds: Double): String {
    val s = max(1, seconds.roundToInt())
    return if (s >= 60) "~${s / 60}m ${s % 60}s left" else "~${s}s left"
}

@Composable
fun MandatoryUpdateScreen(
    manager: GitHubUpdateManager,
    initialState: UpdateState,
    onContinue: () -> Unit = {},
    dark: Boolean = true,
    motion: Int = 0,
    autoUpdate: Boolean = true,
    onAutoUpdateChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()

    var ui by remember {
        mutableStateOf<UpdateUiState>(
            when (initialState) {
                is UpdateState.Available -> UpdateUiState.Downloading()
                is UpdateState.DownloadUnavailable -> UpdateUiState.DownloadUnavailable(initialState.version)
                is UpdateState.Failed -> UpdateUiState.Failed(initialState.message)
                else -> UpdateUiState.Checking
            }
        )
    }
    var release by remember { mutableStateOf((initialState as? UpdateState.Available)?.release) }
    var job by remember { mutableStateOf<Job?>(null) }

    // speed of the current download session, for the "~6s left" estimate
    var sessionStart by remember { mutableLongStateOf(0L) }
    var sessionBytes by remember { mutableLongStateOf(0L) }

    fun startDownload(rel: AppRelease) {
        val previous = job
        job = scope.launch {
            previous?.cancelAndJoin()
            try {
                val installer = manager.downloadUpdate(rel) { done, total ->
                    if (sessionStart == 0L) {
                        sessionStart = System.currentTimeMillis()
                        sessionBytes = done
                    }
                    if (ui is UpdateUiState.Downloading) {
                        ui = UpdateUiState.Downloading(done, total)
                    }
                }
                ui = UpdateUiState.Ready(installer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // a cancelled job may surface as an IO error from the interrupted read
                currentCoroutineContext().ensureActive()
                ui = UpdateUiState.Failed(e.message ?: "Automatic update failed.")
            }
        }
    }

    fun pauseDownload() {
        val cur = ui as? UpdateUiState.Downloading ?: return
        ui = UpdateUiState.Paused(cur.done, cur.total)
        job?.cancel()
    }

    fun resumeDownload() {
        val rel = release ?: return
        val cur = ui as? UpdateUiState.Paused ?: return
        ui = UpdateUiState.Downloading(cur.done, cur.total)
        sessionStart = System.currentTimeMillis()
        sessionBytes = cur.done
        startDownload(rel)
    }

    fun retry() {
        scope.launch {
            ui = UpdateUiState.Checking
            val next = runCatching { manager.checkForUpdate() }
                .getOrElse { UpdateState.Failed(it.message ?: "Update check failed.") }
            when (next) {
                is UpdateState.Available -> {
                    release = next.release
                    ui = UpdateUiState.Downloading()
                    sessionStart = 0L
                    sessionBytes = 0L
                    startDownload(next.release)
                }
                is UpdateState.DownloadUnavailable -> {
                    release = null
                    ui = UpdateUiState.DownloadUnavailable(next.version)
                }
                is UpdateState.Failed -> ui = UpdateUiState.Failed(next.message)
                UpdateState.UpToDate -> onContinue()
                else -> ui = UpdateUiState.Failed("Update check failed.")
            }
        }
    }

    fun install(installer: File) {
        if (ui is UpdateUiState.Installing) return
        ui = UpdateUiState.Installing(installer)
        scope.launch {
            try {
                withContext(Dispatchers.IO) { manager.installUpdate(installer) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ui = UpdateUiState.Failed(e.message ?: "Installation failed.")
            }
        }
    }

    LaunchedEffect(initialState) {
        val available = initialState as? UpdateState.Available ?: return@LaunchedEffect
        sessionStart = 0L
        sessionBytes = 0L
        startDownload(available.release)
    }

    val version = release?.version?.let(::versionTag).orEmpty()

    MaterialTheme(colorScheme = UpdatePalette.scheme) {
        Surface(Modifier.fillMaxSize(), color = UpdatePalette.bg) {
            Box(
                Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.widthIn(max = 576.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(UpdatePalette.card)
                        .padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // version pill on the left, Auto-update switch on the right
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val (pillText, pillDot) = when (val s = ui) {
                            is UpdateUiState.Downloading -> "${version.ifEmpty { "MYtube" }} · Downloading" to UpdatePalette.brand
                            is UpdateUiState.Paused -> "${version.ifEmpty { "MYtube" }} · Paused" to UpdatePalette.muted
                            is UpdateUiState.Ready -> "${version.ifEmpty { "MYtube" }} · Ready" to UpdatePalette.onSurface
                            is UpdateUiState.Installing -> "${version.ifEmpty { "MYtube" }} · Installing" to UpdatePalette.brand
                            is UpdateUiState.Checking -> "Checking for updates" to UpdatePalette.muted
                            is UpdateUiState.Failed -> "Update failed" to UpdatePalette.brand
                            is UpdateUiState.DownloadUnavailable -> "${versionTag(s.version)} · Unavailable" to UpdatePalette.muted
                        }
                        StatusPill(dot = pillDot, text = pillText)
                        AutoUpdateSwitch(checked = autoUpdate, onChange = onAutoUpdateChange)
                    }

                    // progress surface
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(UpdatePalette.surface).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (val s = ui) {
                            is UpdateUiState.Downloading -> {
                                val pct = if (s.total > 0) ((s.done * 100) / s.total).toInt().coerceIn(0, 100) else 0
                                val fraction = if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f
                                val elapsed = (System.currentTimeMillis() - sessionStart) / 1000.0
                                val moved = (s.done - sessionBytes).coerceAtLeast(0L)
                                val speed = if (sessionStart > 0 && elapsed > 0.1 && moved > 0) moved / elapsed else 0.0
                                val remaining = (s.total - s.done).coerceAtLeast(0L)
                                val eta = when {
                                    s.total <= 0 -> "Starting…"
                                    remaining <= 0 -> "Almost done"
                                    speed <= 1.0 -> "Starting…"
                                    else -> formatEta(remaining / speed)
                                }
                                ProgressCard(
                                    heading = "MYtube is updating",
                                    percent = pct,
                                    fraction = fraction,
                                    barColor = UpdatePalette.brand,
                                    indeterminate = false,
                                    phase = if (s.total > 0) "${formatMb(s.done)} / ${formatMb(s.total)} MB" else "Preparing download…",
                                    eta = eta,
                                )
                            }

                            is UpdateUiState.Paused -> {
                                val pct = if (s.total > 0) ((s.done * 100) / s.total).toInt().coerceIn(0, 100) else 0
                                val fraction = if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f
                                ProgressCard(
                                    heading = "Update paused",
                                    percent = pct,
                                    fraction = fraction,
                                    barColor = UpdatePalette.muted,
                                    indeterminate = false,
                                    phase = if (s.total > 0) "${formatMb(s.done)} / ${formatMb(s.total)} MB" else "Paused",
                                    eta = "Paused",
                                )
                            }

                            is UpdateUiState.Ready -> ProgressCard(
                                heading = "MYtube is ready",
                                percent = 100,
                                fraction = 1f,
                                barColor = UpdatePalette.onSurface,
                                indeterminate = false,
                                phase = "${formatMb(s.installer.length())} MB installed",
                                eta = "Ready to restart",
                            )

                            is UpdateUiState.Installing -> ProgressCard(
                                heading = "MYtube is updating",
                                percent = 100,
                                fraction = 1f,
                                barColor = UpdatePalette.onSurface,
                                indeterminate = false,
                                phase = "Installing the update…",
                                eta = "Almost ready",
                            )

                            is UpdateUiState.Checking -> ProgressCard(
                                heading = "Checking for updates",
                                percent = null,
                                fraction = 0f,
                                barColor = UpdatePalette.brand,
                                indeterminate = true,
                                phase = "Looking for a newer release…",
                                eta = null,
                            )

                            is UpdateUiState.Failed -> {
                                Text(
                                    "Update failed",
                                    fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp, color = UpdatePalette.onSurface,
                                )
                                Text(
                                    s.message,
                                    fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium,
                                    color = UpdatePalette.muted,
                                )
                            }

                            is UpdateUiState.DownloadUnavailable -> {
                                Text(
                                    "Update unavailable",
                                    fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.3).sp, color = UpdatePalette.onSurface,
                                )
                                Text(
                                    "Version ${versionTag(s.version)} of MYtube-PC doesn't include a direct Windows .exe installer, " +
                                        "so MYtube can't update itself from inside the app yet. Please try again when a compatible " +
                                        "release is published.",
                                    fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium,
                                    color = UpdatePalette.muted,
                                )
                            }
                        }
                    }

                    // bottom pill actions
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        when (val s = ui) {
                            is UpdateUiState.Downloading -> {
                                PillButton("Pause", Sym.Pause.outline) { pauseDownload() }
                                Spacer(Modifier.width(8.dp))
                                PillButton("Relaunch MYtube", Sym.Refresh.outline, iconAfter = true, primary = true, enabled = false) {}
                            }

                            is UpdateUiState.Paused -> {
                                PillButton("Resume", Sym.PlayArrow.outline) { resumeDownload() }
                                Spacer(Modifier.width(8.dp))
                                PillButton("Relaunch MYtube", Sym.Refresh.outline, iconAfter = true, primary = true, enabled = false) {}
                            }

                            is UpdateUiState.Ready -> {
                                PillButton("Restart now", Sym.Refresh.outline, iconAfter = true, primary = true) { install(s.installer) }
                            }

                            is UpdateUiState.Installing -> {
                                PillButton("Installing…", null, primary = true, enabled = false) {}
                            }

                            is UpdateUiState.Failed -> {
                                PillButton("Try again", Sym.Refresh.outline, iconAfter = true, primary = true) { retry() }
                            }

                            is UpdateUiState.DownloadUnavailable -> {
                                PillButton("Continue", null, primary = true) { onContinue() }
                            }

                            is UpdateUiState.Checking -> {
                                PillButton("Checking…", null, primary = true, enabled = false) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(dot: Color, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(UpdatePalette.highest)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Text(
            text,
            fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.sp,
            color = UpdatePalette.onSurface, maxLines = 1,
        )
    }
}

@Composable
private fun AutoUpdateSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg by animateColorAsState(
        targetValue = if (hovered) UpdatePalette.high else UpdatePalette.surface,
        animationSpec = tween(120),
        label = "autoUpdateBg",
    )
    val track by animateColorAsState(
        targetValue = if (checked) UpdatePalette.onSurface else UpdatePalette.highest,
        animationSpec = tween(180),
        label = "autoUpdateTrack",
    )
    val thumb by animateColorAsState(
        targetValue = if (checked) UpdatePalette.card else UpdatePalette.muted,
        animationSpec = tween(180),
        label = "autoUpdateThumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 19.dp else 3.dp,
        animationSpec = tween(180),
        label = "autoUpdateThumbOffset",
    )
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(999.dp)).background(bg)
            .clickable(interactionSource = interaction, indication = null, role = Role.Switch) {
                onChange(!checked)
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Auto-update",
            fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.sp,
            color = UpdatePalette.onSurface, maxLines = 1,
        )
        Box(Modifier.size(width = 36.dp, height = 20.dp).clip(RoundedCornerShape(999.dp)).background(track)) {
            Box(
                Modifier.offset(x = thumbOffset, y = 3.dp).size(14.dp).clip(CircleShape).background(thumb),
            )
        }
    }
}

@Composable
private fun ProgressCard(
    heading: String,
    percent: Int?,
    fraction: Float,
    barColor: Color,
    indeterminate: Boolean,
    phase: String,
    eta: String?,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(180),
        label = "updateFraction",
    )
    val numeric = TextStyle(fontFeatureSettings = "tnum")

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            heading,
            fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp, color = UpdatePalette.onSurface,
        )
        if (percent != null) {
            Text(
                "$percent%",
                fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp, color = UpdatePalette.onSurface, style = numeric,
            )
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (indeterminate) {
            LinearProgressIndicator(
                modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(999.dp)),
                color = barColor,
                trackColor = UpdatePalette.highest,
            )
        } else {
            Box(
                Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(999.dp)).background(UpdatePalette.highest),
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(animated).clip(RoundedCornerShape(999.dp)).background(barColor),
                )
            }
        }
        Box(
            Modifier.size(6.dp).clip(CircleShape)
                .background(if (indeterminate) UpdatePalette.highest else barColor),
        )
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            phase,
            fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
            color = UpdatePalette.muted, style = numeric,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (eta != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                eta,
                fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
                color = UpdatePalette.onSurface, style = numeric, maxLines = 1,
            )
        }
    }
}

@Composable
private fun PillButton(
    text: String,
    icon: ImageVector?,
    iconAfter: Boolean = false,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val base = if (primary) UpdatePalette.onSurface else UpdatePalette.highest
    val hover = if (primary) Color(0xFFF3F1F5) else UpdatePalette.high
    val bg by animateColorAsState(
        targetValue = if (hovered || pressed) hover else base,
        animationSpec = tween(120),
        label = "pillBg",
    )
    val fg = if (primary) UpdatePalette.bg else UpdatePalette.onSurface

    Row(
        Modifier.height(44.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null && !iconAfter) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = fg)
        }
        Text(
            text,
            fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.sp,
            color = fg, maxLines = 1,
        )
        if (icon != null && iconAfter) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = fg)
        }
    }
}
