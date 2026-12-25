package app.mytube.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The developer credit popup: Videsh Karmakar's photo, a quiet thanks and his links.
 * It shows at random while the app is idle, never while a video or a song plays, and never over another dialog
 * (the shared schedule lives in WebsitePromo.kt, so the two popups never land on top of each other).
 * It arrives on a soft spring (scrim fades, card rises and settles) and leaves on a short fade; Esc, the close
 * button or a click outside closes it.
 */

private const val CREDIT_PHOTO = "https://cdn.phototourl.com/member/2026-11-17-5a49e987-e682-44a4-be07-82fb958b4929.png"
private const val CREDIT_NAME = "Videsh Karmakar"

private data class DevLink(val label: String, val url: String, val icon: ImageVector)

private val DEV_LINKS = listOf(
    DevLink("Web", "https://videshkarmakarlive.vercel.app/", Sym.Language.outline),
    DevLink("Spotify", "https://open.spotify.com/artist/2eJEzi0mzJB60zVJf0OjWP", Sym.Music.outline),
    DevLink("Instagram", "https://www.instagram.com/code.red_videsh/", Sym.PhotoCamera.outline),
    DevLink("YouTube", "https://www.youtube.com/@videshkarmakar2000", Sym.PlayCircle.outline),
    DevLink("Facebook", "https://www.facebook.com/gfx.videsh", Sym.Person.outline),
)

/**
 * The shared frame of both promos: the dimmed page behind (a click closes it), the card that springs in and
 * leaves on a short fade, Back (Esc on the desktop) to close, and the two helpers the content uses for its
 * stagger and its own close button. [dismiss] clears the popup's flag when the exit has finished.
 */
@Composable
internal fun PromoOverlay(app: AppState, dismiss: () -> Unit, body: @Composable ColumnScope.(leave: () -> Float, close: () -> Unit) -> Unit) {
    val c = MaterialTheme.colorScheme
    val motion = Moving.any
    var closing by remember { mutableStateOf(false) }
    val appear = remember { Animatable(0f) }
    val scrim = remember { Animatable(0f) }
    val leave = remember { Animatable(0f) }
    val close = { if (!closing) closing = true }

    // Back (Esc on the desktop) closes it too
    DisposableEffect(Unit) {
        val hook = { close(); true }
        app.backHooks.add(hook)
        onDispose { app.backHooks.remove(hook) }
    }
    LaunchedEffect(Unit) {
        if (motion) {
            launch { scrim.animateTo(1f, tween(320, easing = Motion.out)) }
            appear.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 360f))
        } else {
            scrim.snapTo(1f)
            appear.snapTo(1f)
        }
    }
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        if (motion) {
            launch { scrim.animateTo(0f, tween(220, easing = Motion.emphasizedOut)) }
            leave.animateTo(1f, tween(220, easing = Motion.emphasizedOut))
        } else leave.snapTo(1f)
        dismiss()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // the dimmed page behind: a click closes the popup
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { alpha = scrim.value }
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
        )
        Column(
            Modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()
                .graphicsLayer {
                    val p = appear.value
                    val out = leave.value
                    alpha = p.coerceIn(0f, 1f) * (1f - out)
                    val k = (0.94f + 0.06f * p) * (1f - 0.04f * out)
                    scaleX = k; scaleY = k
                    translationY = (1f - p) * 22.dp.toPx() + out * 8.dp.toPx()
                }
                .clip(Round(16.dp))
                .background(c.surfaceContainerLow)
                .border(1.dp, c.outline, Round(16.dp))
                // a tap on the card itself stays here, so it never reaches the scrim behind it
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp),
        ) { body({ leave.value }, close) }
    }
}

/** a group of the card that settles in a little after the one before it, and fades with the card on the way out */
@Composable
internal fun PromoReveal(delayMs: Long, motion: Boolean, leave: () -> Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val enter = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) {
            delay(delayMs)
            enter.animateTo(1f, tween(280, easing = Motion.out))
        }
    }
    Box(
        modifier.graphicsLayer {
            val p = enter.value
            alpha = p.coerceIn(0f, 1f) * (1f - leave())
            translationY = (1f - p) * 8.dp.toPx()
        },
    ) { content() }
}

/** the round close button: on the card's surface, or floating over a picture ([floating]) */
@Composable
internal fun PromoCloseButton(onClick: () -> Unit, floating: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val focused by touch.collectIsFocusedAsState()
    val pressed by touch.collectIsPressedAsState()
    val bg by animateColorAsState(
        when {
            floating && hovered -> c.background.copy(alpha = 0.95f)
            floating -> c.background.copy(alpha = 0.78f)
            hovered -> c.surfaceContainerHigh
            else -> c.surfaceContainer
        },
        tween(Motion.SHORT), label = "promoCloseBg",
    )
    val ink by animateColorAsState(if (hovered) c.onSurface else c.onSurfaceVariant, tween(Motion.SHORT), label = "promoCloseInk")
    val edge by animateColorAsState(if (focused) c.onSurface.copy(alpha = 0.6f) else c.outline, tween(Motion.SHORT), label = "promoEdge")
    val dip by animateFloatAsState(if (pressed) 0.94f else 1f, tween(Motion.SHORT), label = "promoCloseDip")
    Box(
        Modifier.graphicsLayer { scaleX = dip; scaleY = dip }
            .size(32.dp).clip(Round(50)).background(bg).border(1.dp, edge, Round(50))
            .hoverable(touch).clickable(interactionSource = touch, indication = null, role = Role.Button, onClickLabel = tr("Close"), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Sym.Close.outline, tr("Close"), Modifier.size(16.dp), tint = ink) }
}

@Composable
internal fun DeveloperCreditPopup(app: AppState) {
    val c = MaterialTheme.colorScheme
    val motion = Moving.any
    PromoOverlay(app, dismiss = { app.creditOpen = false }) { leave, close ->
        // brand mark on the left, close on the right
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(width = 28.dp, height = 20.dp).clip(Round(6.dp)).background(Red),
                    contentAlignment = Alignment.Center,
                ) { Icon(Sym.PlayArrow.fill, null, Modifier.size(14.dp), tint = Color.White) }
                Text(
                    "MYtube", Modifier.padding(start = 8.dp), fontSize = 14.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold, color = c.onSurface,
                )
            }
            PromoCloseButton(close)
        }
        // the developer's photo: the one rich element of the screen
        Box(
            Modifier.padding(top = 16.dp).fillMaxWidth().aspectRatio(1106f / 622f)
                .clip(Round(12.dp)).background(c.surfaceContainer).border(1.dp, c.outline, Round(12.dp)),
        ) {
            AsyncImage(CREDIT_PHOTO, CREDIT_NAME, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        // name and a quiet thanks, left aligned
        Text(
            CREDIT_NAME, Modifier.padding(top = 16.dp), fontSize = 20.sp, lineHeight = 28.sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp, color = c.onSurface,
        )
        Text(
            tr("Thanks for using MYtube"), Modifier.padding(top = 4.dp), fontSize = 13.sp, lineHeight = 18.sp,
            color = c.onSurfaceVariant,
        )
        // the links
        Row(Modifier.padding(top = 20.dp).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                tr("Connect"), Modifier.weight(1f), fontSize = 12.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.Medium, color = c.onSurfaceVariant,
            )
            Text(
                "MYtube ${installedVersion()}", fontSize = 11.sp, lineHeight = 16.sp,
                fontFamily = FontFamily.Monospace, color = c.onSurfaceVariant,
            )
        }
        Row(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, link) in DEV_LINKS.withIndex()) DevLinkTile(app, link, i, motion, leave)
        }
    }
}

@Composable
private fun RowScope.DevLinkTile(app: AppState, link: DevLink, index: Int, motion: Boolean, leave: () -> Float) {
    val c = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val focused by touch.collectIsFocusedAsState()
    val pressed by touch.collectIsPressedAsState()
    // each tile settles in just after the one before it, once the card has landed
    val enter = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) {
            delay(90L + index * 45L)
            enter.animateTo(1f, tween(280, easing = Motion.out))
        }
    }
    val dip by animateFloatAsState(if (pressed) 0.96f else 1f, tween(Motion.SHORT), label = "creditTileDip")
    val bg by animateColorAsState(if (hovered) c.surfaceContainerHigh else c.surfaceContainer, tween(Motion.SHORT), label = "creditTileBg")
    val ink by animateColorAsState(if (hovered) c.onSurface else c.onSurfaceVariant, tween(Motion.SHORT), label = "creditTileInk")
    val edge by animateColorAsState(if (focused) c.onSurface.copy(alpha = 0.6f) else c.outline, tween(Motion.SHORT), label = "creditTileEdge")
    Column(
        Modifier.weight(1f).height(60.dp)
            .graphicsLayer {
                val p = enter.value
                alpha = p.coerceIn(0f, 1f) * (1f - leave())
                translationY = (1f - p) * 8.dp.toPx()
                scaleX = dip; scaleY = dip
            }
            .clip(Round(10.dp)).background(bg).border(1.dp, edge, Round(10.dp))
            .hoverable(touch)
            .clickable(interactionSource = touch, indication = null, role = Role.Button, onClickLabel = link.label) {
                app.platform.openExternal(link.url)
            },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(link.icon, null, Modifier.size(18.dp), tint = ink)
        Text(
            link.label, Modifier.padding(top = 4.dp), fontSize = 11.sp, lineHeight = 14.sp,
            fontWeight = FontWeight.Medium, color = ink, maxLines = 1,
        )
    }
}
