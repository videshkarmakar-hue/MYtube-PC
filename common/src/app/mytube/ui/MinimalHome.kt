package app.mytube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mytube.engine.Item
import app.mytube.engine.Video
import kotlinx.coroutines.launch

/*
 * The Minimal look on a computer (Settings → Display → Design → Minimal), from the "MYtube — Minimalist
 * Sidebar Home" mock: the top bar with a red play mark, a pill search box and the avatar; the side menu with
 * Home, Short, You, Subscription, More and Settings; and Home as three columns of cards under a topic strip.
 * The other pages keep their own layout, with the Minimal colours.
 */

/** rows, the open one a rounded quiet pill with its filled icon; hovered ones a soft box */
@Composable
private fun MinNavRow(label: String, icon: ImageVector, selected: Boolean, trailing: ImageVector? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val shape = Round(50)
    Row(
        Modifier.fillMaxWidth().height(40.dp).hoverable(hover).tvClickable(shape, sink = 0.98f, onClick = onClick).clip(shape)
            .background(
                when {
                    selected -> c.surfaceContainerHigh
                    hovered -> c.surfaceContainerLow
                    else -> Color.Transparent
                },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (selected) c.onSurface else c.onSurfaceVariant)
        Text(
            label, color = if (selected) c.onSurface else c.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp).weight(1f),
        )
        if (trailing != null) Icon(trailing, null, Modifier.size(18.dp), tint = c.onSurfaceVariant)
    }
}

@Composable
private fun MinNavLine() = HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

/**
 * The side menu of the Minimal mock: Home, Short, then You, Subscription and More with their pages under
 * them, then Settings; the credit line at the foot.
 */
@Composable
internal fun MinimalGuide(app: AppState, cur: Screen, root: Screen?) {
    val c = MaterialTheme.colorScheme
    val lib by app.store.lib.state.collectAsState()
    val set by app.store.settings.state.collectAsState()
    var youOpen by remember { mutableStateOf(false) }
    var subsOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    Box(Modifier.width(240.dp).fillMaxHeight()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            MinNavRow(tr("Home"), Sym.Home.fill, cur == Screen.Home) { app.go(Screen.Home) }
            if (!app.noShorts) MinNavRow(tr("Shorts"), Sym.Bolt.outline, cur == Screen.Shorts) { app.go(Screen.Shorts) }
            MinNavLine()
            MinNavRow(
                tr("Library"), Sym.Person.outline, cur == Screen.Library || cur == Screen.History || cur == Screen.Downloads || cur == Screen.Stats,
                trailing = if (youOpen) Sym.KeyboardArrowUp.outline else Sym.KeyboardArrowDown.outline,
            ) {
                if (!youOpen) app.go(Screen.Library)
                youOpen = !youOpen
            }
            if (youOpen) {
                MinNavRow(tr("History"), Sym.History.outline, cur == Screen.History) { app.go(Screen.History) }
                MinNavRow(tr("Watch later"), Sym.WatchLater.outline, cur == Screen.Local("wl")) { app.go(Screen.Local("wl")) }
                MinNavRow(tr("Liked videos"), Sym.ThumbUp.outline, cur == Screen.Local("likes")) { app.go(Screen.Local("likes")) }
                MinNavRow(tr("Downloads"), Sym.Download.outline, cur == Screen.Downloads) { app.go(Screen.Downloads) }
                MinNavRow(tr("Watch time"), Sym.BarChart.outline, cur == Screen.Stats) { app.go(Screen.Stats) }
            }
            MinNavRow(
                tr("Subscriptions"), Sym.Subscriptions.outline, cur == Screen.Subs,
                trailing = if (subsOpen) Sym.KeyboardArrowUp.outline else Sym.KeyboardArrowDown.outline,
            ) {
                if (!subsOpen) app.go(Screen.Subs)
                subsOpen = !subsOpen
            }
            if (subsOpen) {
                val subs = lib.subs.entries.sortedByDescending { it.value.at }
                MinNavRow(tr("Manage subscriptions"), Sym.Subscriptions.outline, cur == Screen.ManageSubs) { app.go(Screen.ManageSubs) }
                for ((id, s) in subs) {
                    val sel = cur is Screen.Channel && cur.id == id
                    Row(
                        Modifier.fillMaxWidth().height(36.dp).clip(Round(50)).background(if (sel) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                            .clickable { app.go(Screen.Channel(id, s.name)) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(channelAvatar(app, id, s.thumb), 24)
                        Text(s.name.ifEmpty { id }, Modifier.padding(start = 12.dp).weight(1f), fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            if (!set.hideMusicTab || TOPICS.isNotEmpty()) {
                MinNavRow(
                    tr("More"), Sym.MoreVert.outline, false,
                    trailing = if (moreOpen) Sym.KeyboardArrowUp.outline else Sym.KeyboardArrowDown.outline,
                ) { moreOpen = !moreOpen }
                if (moreOpen) {
                    if (!set.hideMusicTab) MinNavRow("Music", Sym.Music.outline, cur == Screen.Music) { app.go(Screen.Music) }
                    for ((k, _) in TOPICS) MinNavRow(tr(k), Sym.Explore.outline, cur is Screen.Topic && cur.key == k) { app.go(Screen.Topic(k)) }
                    for (f in set.feeds) MinNavRow(f.name, Sym.Feed.outline, cur is Screen.Feed && cur.name == f.name) { app.go(Screen.Feed(f.name)) }
                }
            }
            MinNavLine()
            MinNavRow(tr("Settings"), Sym.Settings.outline, cur == Screen.Settings || cur is Screen.SettingsPage) { app.go(Screen.Settings) }
            MinNavRow(tr("Developer credit"), Sym.Info.outline, cur == Screen.DeveloperCredit) { app.go(Screen.DeveloperCredit) }
            MinNavRow(tr("MYtube info"), Sym.Info.outline, cur == Screen.MytubeInfo) { app.go(Screen.MytubeInfo) }
            Text("© Crafted By VIDESH KARMAKAR", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = c.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, top = 32.dp))
        }
    }
}

/** the Minimal side menu over the page (the video page, or a window too narrow for it beside the page) */
@Composable
internal fun MinimalGuideOverlay(app: AppState, cur: Screen, root: Screen?, close: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close))
        Column(Modifier.fillMaxHeight().background(c.background)) {
            Row(Modifier.height(64.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                MinBarButton(Sym.Menu.outline, tr("Menu"), close)
                Row(Modifier.padding(start = 8.dp).clickable { close(); app.go(Screen.Home) }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 28.dp, height = 20.dp).clip(Round(6.dp)).background(Red), contentAlignment = Alignment.Center) {
                        Icon(Sym.PlayArrow.fill, null, Modifier.size(16.dp), tint = Color.White)
                    }
                    Text("MYtube", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { MinimalGuide(app, cur, root) }
        }
    }
}

/** a round icon button of the Minimal top bar: quiet grey, a box behind it as the pointer rests on it */
@Composable
private fun MinBarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.size(40.dp).hoverable(hover).clip(Round(50))
            .background(if (hovered) c.surfaceContainerHigh else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(20.dp), tint = c.onSurface) }
}

/** the Minimal top bar: menu and the red play mark with the name, the pill search box, the bell and the avatar */
@Composable
internal fun MinimalTopBar(app: AppState, onMenu: (() -> Unit)? = null, page: Screen = app.current, depth: Int = app.stack.size) {
    val set by app.store.settings.state.collectAsState()
    val incognito by app.store.incognito.collectAsState()
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onMenu != null) MinBarButton(Sym.Menu.outline, tr("Menu"), onMenu)
        if (depth > 1) MinBarButton(Sym.ArrowBack.outline, tr("Back")) { app.back() }
        Row(Modifier.padding(start = 8.dp).clip(Round(6.dp)).clickable { app.go(Screen.Home) }.padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 28.dp, height = 20.dp).clip(Round(6.dp)).background(Red), contentAlignment = Alignment.Center) {
                Icon(Sym.PlayArrow.fill, null, Modifier.size(16.dp), tint = Color.White)
            }
            if (!set.hideLogo) Text("MYtube", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp,
                modifier = Modifier.padding(start = 8.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            DeskSearchBox(app, Modifier.widthIn(max = 448.dp).fillMaxWidth().padding(horizontal = 24.dp), pill = true)
        }
        if (incognito) Box {
            MinBarButton(Sym.Incognito.fill, tr("Turn off incognito")) { app.store.incognito.value = false; app.toast(tr("Incognito off")) }
        }
        if (app.bellShown()) NotifBell(app)
        PersonButton(app)
    }
}

/**
 * The Minimal Home feed: the topic strip (All, New to you, Discover and the topics) over three columns of
 * cards, each a 16:9 picture, the channel's circle, two lines of title and the channel · views · age line.
 */
@Composable
internal fun MinimalFeed(
    app: AppState, items: List<Item>, loading: Boolean, onEnd: suspend () -> Unit,
    header: @Composable () -> Unit, refresh: (suspend () -> Unit)? = null,
) {
    val state = rememberLazyGridState()
    val scope = rememberQuietScope()
    val hideWatched = app.store.settings.state.collectAsState().value.hideWatched
    val pos = if (hideWatched) app.store.lib.state.collectAsState().value.pos else emptyMap()
    val words = app.store.settings.state.collectAsState().value.blockWords
    val slop = aiSlopSet(app)
    val hidden = app.store.taste.state.collectAsState().value.hiddenChannels.toSet()
    val noShorts = app.noShorts
    val videos = items.filterIsInstance<Video>().distinctBy { it.id }.filter {
        app.kidsAllow(it.channelId) && !app.dismissed(it) && !(noShorts && it.short) && it.channelId !in hidden &&
            !(hideWatched && seenToEnd(pos[it.id])) && !blockedBy(words, it) && it.channelId !in slop
    }
    LaunchedEffect(state, videos.size) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            val info = state.layoutInfo
            if (info.totalItemsCount > 0 && last >= info.totalItemsCount - 6) scope.launch { onEnd() }
        }
    }
    Refreshable(app, refresh, atTop = { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }, toTop = {
        if (state.firstVisibleItemIndex > 8) state.scrollToItem(8)
        state.animateScrollToItem(0)
    }) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            state = state,
            modifier = Modifier.fillMaxSize().let { if (!app.platform.touch) it.scrollBar(state) else it },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
            contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 4.dp, bottom = 48.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "chips") { MinimalTopicStrip(app) }
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") { header() }
            itemsIndexed(videos, key = { _, v -> v.id }) { i, v ->
                MinimalVideoCard(v, app, queue = videos, earlier = videos.take(i))
            }
            if (loading) item(span = { GridItemSpan(maxLineSpan) }, key = "busy") { Busy() }
        }
    }
}

/** the topic strip of the Minimal Home: the feed modes, then each topic opens its page */
@Composable
private fun MinimalTopicStrip(app: AppState) {
    val root = app.stack.firstOrNull() ?: Screen.Home
    val onHome = root == Screen.Home
    val mode = homeMode(app)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MinChip(tr("All"), onHome && mode == 0) { if (onHome) HomeCtl.show(0) else app.go(Screen.Home) }
        MinChip(tr("New to you"), onHome && mode == 2) { HomeCtl.show(2) }
        MinChip(tr("Discover"), onHome && mode == 1) { HomeCtl.show(1) }
        for ((k, _) in TOPICS) MinChip(tr(k), root is Screen.Topic && root.key == k) { app.go(Screen.Topic(k)) }
    }
}

/** one card of the Minimal Home grid, as the mock draws it: rounded 16:9 picture, circle, title, channel · views · age */
@Composable
private fun MinimalVideoCard(v: Video, app: AppState, queue: List<Video> = emptyList(), earlier: List<Video> = emptyList()) {
    if (app.dismissed(v)) return
    if (!app.kidsAllow(v.channelId)) return
    val calm = app.store.settings.value.calm
    val c = MaterialTheme.colorScheme
    val menu = remember { mutableStateOf(false) }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val shape = Round(12.dp)
    Column(Modifier.fillMaxWidth().hoverable(hover).tvClickable(shape, onLongClick = { menu.value = true }) { app.watch(v, queue, before = earlier) }) {
        Box(Modifier.fillMaxWidth()) {
            if (!app.store.settings.value.hideThumbs) Thumb(v, app, Modifier.fillMaxWidth(), rounded = 12)
            if (hovered || menu.value) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).background(c.background.copy(alpha = 0.85f), Round(50))) {
                VideoMenu(v, app, openState = menu)
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (v.channelId.isNotEmpty()) {
                Avatar(channelAvatar(app, v.channelId, v.avatar), 36,
                    Modifier.notOnTv().border(1.dp, c.outlineVariant, androidx.compose.foundation.shape.CircleShape)
                        .clickable { app.go(Screen.Channel(v.channelId, v.author)) })
            }
            Column(Modifier.weight(1f)) {
                Text(titleOf(v, app), fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(v.details(app, calm), fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
