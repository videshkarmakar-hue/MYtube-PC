package com.videshkarmakar.mytubepc.updater

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun AppUpdateController(
    currentVersion: String,
    dark: Boolean = true,
    motion: Int = 0,
    autoUpdate: Boolean = true,
    onAutoUpdateChange: (Boolean) -> Unit = {},
    normalApplication: @Composable () -> Unit
) {
    val manager = remember {
        GitHubUpdateManager(currentVersion)
    }

    // Whether this launch updates by itself is decided once: flipping the switch on the
    // updater screen stops the next open from checking, not the update already on screen.
    val checkOnStart = remember { autoUpdate }

    var updateState by remember {
        mutableStateOf<UpdateState>(
            if (checkOnStart) UpdateState.Checking else UpdateState.UpToDate
        )
    }

    LaunchedEffect(Unit) {
        if (!checkOnStart) return@LaunchedEffect
        // Fail open: a slow, unreachable or missing (HTTP 404) GitHub release must never
        // keep the app from starting; only a real available update may take over the screen.
        updateState = withTimeoutOrNull(15_000) { manager.checkForUpdate() }
            ?: UpdateState.Failed("Update check timed out.")
    }

    when (val state = updateState) {
        UpdateState.Checking -> {
            CheckingSplash(dark = dark, motion = motion)
        }

        UpdateState.UpToDate,
        is UpdateState.Failed -> {
            // No release yet, offline, timed out or auto-update off: the app simply opens.
            normalApplication()
        }

        is UpdateState.DownloadUnavailable -> {
            // A newer release exists but has no direct .exe: explain that here, in the app
            // (never send the user to the GitHub release page); Continue is the only way on.
            MandatoryUpdateScreen(
                manager = manager,
                initialState = state,
                onContinue = { updateState = UpdateState.UpToDate },
                dark = dark,
                motion = motion,
                autoUpdate = autoUpdate,
                onAutoUpdateChange = onAutoUpdateChange
            )
        }

        is UpdateState.Available -> {
            MandatoryUpdateScreen(
                manager = manager,
                initialState = state,
                onContinue = { updateState = UpdateState.UpToDate },
                dark = dark,
                motion = motion,
                autoUpdate = autoUpdate,
                onAutoUpdateChange = onAutoUpdateChange
            )
        }

        else -> {
            MandatoryUpdateScreen(
                manager = manager,
                initialState = state,
                onContinue = { updateState = UpdateState.UpToDate },
                dark = dark,
                motion = motion,
                autoUpdate = autoUpdate,
                onAutoUpdateChange = onAutoUpdateChange
            )
        }
    }
}

/**
 * The first screen while the update check runs: the app's own colours and mark, breathing
 * gently (Settings → Display → Motion stills it), instead of a bare spinner on white.
 * [dark] matches the window background chosen in Main before the first frame.
 */
@Composable
fun CheckingSplash(dark: Boolean = true, motion: Int = 0) {
    val bg = if (dark) Color(0xFF0F0F0F) else Color(0xFFFFFFFF)
    val fg = if (dark) Color(0xFFF5F5F5) else Color(0xFF111111)
    // the middle colour of the logo's orange-to-pink play triangle
    val accent = Color(0xFFEF3350)
    val transition = rememberInfiniteTransition(label = "splashPulse")
    val duration = if (motion == 1) 1500 else 850
    val still = motion == 2
    val pulse = transition.animateFloat(
        initialValue = if (still) 1f else 0.94f,
        targetValue = if (still) 1f else 1.06f,
        animationSpec = infiniteRepeatable(tween(duration, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "splashScale",
    ).value
    Box(Modifier.fillMaxSize().background(bg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(260.dp).graphicsLayer { scaleX = pulse; scaleY = pulse; alpha = 0.55f }
                        .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent)))
                )
                Image(
                    painterResource("icon.png"),
                    contentDescription = null,
                    Modifier.size(84.dp).clip(RoundedCornerShape(24.dp))
                        .graphicsLayer { scaleX = pulse; scaleY = pulse },
                )
            }
            Spacer(Modifier.height(20.dp))
            Text("MYtube", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = fg)
            Spacer(Modifier.height(28.dp))
            CircularProgressIndicator(color = accent, modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
            Spacer(Modifier.height(14.dp))
            Text("Checking for updates…", fontSize = 14.sp, color = fg.copy(alpha = 0.65f))
        }
    }
}
