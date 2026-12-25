package app.mytube.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/*
 * The developer website promo: Videsh Karmakar's banner, one line about his software, and a link to his site.
 * It shares the random schedule with the credit popup (PromoEffects): one of the two shows at a random idle time,
 * never while a video or song streams, never over another dialog, and with a quiet gap between shows.
 */

private const val WEBSITE_URL = "https://videshkarmakarlive.vercel.app/"
private const val PROMO_PHOTO = "https://cdn.phototourl.com/member/2026-12-19-c7367058-97da-4edc-9f1a-b5f4940223eb.png"

/** first look, once the app has settled */
private const val FIRST_MIN_MS = 3 * 60_000L
private const val FIRST_MAX_MS = 8 * 60_000L
/** a video is playing or another dialog is open: look again a little later */
private const val RETRY_MIN_MS = 60_000L
private const val RETRY_MAX_MS = 150_000L
/** the quiet gap after a popup closes */
private const val GAP_MIN_MS = 20 * 60_000L
private const val GAP_MAX_MS = 40 * 60_000L

/** whether a promo may open now: the app is idle, no video is streaming, and no dialog is in front */
internal fun promoCanShow(app: AppState): Boolean {
    val s = app.store.settings.value
    if (app.extra || app.platform.tv || app.pip || app.fullscreen) return false
    if (s.kids || s.simple || s.lang.isEmpty() || !s.welcomed) return false
    if (kofiDue(s)) return false
    if (app.creditOpen || app.promoOpen || app.update != null || app.reminder != null || app.crash != null || app.discord ||
        app.importAsk != null || app.offline.asking != null || app.playback.soundOpen || app.chaptersOpen ||
        app.casting.picking) return false
    val p = app.store.people.value
    if (!app.whoAsked && p.askOnOpen && p.names.size > 1) return false
    // never interrupt a stream: no video page, no Shorts, no music page, nothing playing or buffering
    val cur = app.current
    if (cur is Screen.Watch || cur is Screen.Shorts || cur is Screen.NowPlaying || cur is Screen.Settings || cur is Screen.SettingsPage) return false
    val st = app.player.state.value
    return !(st.playing || st.buffering || app.playback.loading)
}

/** the random schedule of both promos, once per app: pick one, wait for an idle moment, show it, then rest */
@Composable
internal fun PromoEffects(app: AppState) {
    LaunchedEffect(app) {
        if (app.extra) return@LaunchedEffect
        val rnd = kotlin.random.Random(System.currentTimeMillis())
        delay(rnd.nextLong(FIRST_MIN_MS, FIRST_MAX_MS))
        while (true) {
            val website = rnd.nextBoolean()
            while (!promoCanShow(app)) delay(rnd.nextLong(RETRY_MIN_MS, RETRY_MAX_MS))
            if (website) app.promoOpen = true else app.creditOpen = true
            snapshotFlow { if (website) app.promoOpen else app.creditOpen }.first { !it }
            delay(rnd.nextLong(GAP_MIN_MS, GAP_MAX_MS))
        }
    }
}

@Composable
internal fun WebsitePromoPopup(app: AppState) {
    val c = MaterialTheme.colorScheme
    val motion = Moving.any
    PromoOverlay(app, dismiss = { app.promoOpen = false }) { leave, close ->
        // the banner, with the close button floating over its top right corner
        PromoReveal(60L, motion, leave, Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .clip(Round(12.dp)).background(c.surfaceContainer).border(1.dp, c.outline, Round(12.dp)),
            ) {
                AsyncImage(PROMO_PHOTO, "Videsh Karmakar", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { PromoCloseButton(close, floating = true) }
            }
        }
        // the words, quiet and left aligned
        PromoReveal(110L, motion, leave, Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text(
                    "Videsh Karmakar · Software", fontSize = 12.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium, color = c.onSurfaceVariant,
                )
                Text(
                    tr("Visit my official website"), Modifier.padding(top = 4.dp), fontSize = 20.sp, lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp, color = c.onSurface,
                )
                Text(
                    tr("Independently built web and Android software"), Modifier.padding(top = 4.dp),
                    fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant,
                )
            }
        }
        // two actions: leave quietly on the left, open the site on the right
        PromoReveal(160L, motion, leave, Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                PromoLaterButton(close)
                PromoExploreButton {
                    app.platform.openExternal(WEBSITE_URL)
                    close()
                }
            }
        }
    }
}

@Composable
private fun PromoLaterButton(onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val focused by touch.collectIsFocusedAsState()
    val ink by animateColorAsState(if (hovered) c.onSurface else c.onSurfaceVariant, tween(Motion.SHORT), label = "promoLaterInk")
    Box(
        Modifier.clip(Round(8)).border(1.dp, if (focused) c.onSurface.copy(alpha = 0.6f) else Color.Transparent, Round(8))
            .hoverable(touch)
            .clickable(interactionSource = touch, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) { Text(tr("Not now"), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = ink) }
}

@Composable
private fun PromoExploreButton(onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val focused by touch.collectIsFocusedAsState()
    val pressed by touch.collectIsPressedAsState()
    // an off-white pill with dark ink on a dark theme (and the other way round on a light one): the one bright thing
    val ink = c.surface
    val fade by animateFloatAsState(if (hovered) 0.88f else 1f, tween(Motion.SHORT), label = "promoBtnFade")
    val dip by animateFloatAsState(if (pressed) 0.96f else 1f, tween(Motion.SHORT), label = "promoBtnDip")
    Row(
        Modifier.graphicsLayer { alpha = fade; scaleX = dip; scaleY = dip }
            .clip(Round(50)).background(c.onSurface)
            .border(1.dp, if (focused) c.secondary else Color.Transparent, Round(50))
            .hoverable(touch)
            .clickable(interactionSource = touch, indication = null, role = Role.Button, onClickLabel = tr("Explore software"), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr("Explore software"), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = ink)
        Icon(Sym.ChevronRight.outline, null, Modifier.padding(start = 4.dp).size(16.dp), tint = ink)
    }
}
