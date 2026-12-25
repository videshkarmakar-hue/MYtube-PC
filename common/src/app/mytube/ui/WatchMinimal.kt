package app.mytube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mytube.data.Store
import app.mytube.engine.Channel
import app.mytube.engine.Comment
import app.mytube.engine.Chapter
import app.mytube.engine.Dislikes
import app.mytube.engine.Item
import app.mytube.engine.Playlist
import app.mytube.engine.Video
import app.mytube.engine.YouTube
import app.mytube.rec.Learn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/*
 * The Minimal look's watch page (Settings → Display → Design → Minimal), from the "YouTube Minimal" mock:
 * a 16:9 player and its details in a centred column on the left, the recommendations in a narrow column
 * on the right with All / Related / For You chips. Hairline borders, quiet grey pills and a mono time.
 * Every setting of the other watch page still holds (what sits under the video, comments, transcript...).
 */

@Composable
internal fun WatchMinimal(app: AppState) {
    val pb = app.playback
    val v = pb.video
    if (v == null) {
        Empty(tr("Nothing is playing"))
        return
    }
    val set = app.store.settings.value
    val c = MaterialTheme.colorScheme
    val hidden = set.hideUnder
    fun has(part: String) = part !in hidden
    val token = pb.details?.commentsToken?.takeIf { !set.hideComments }
    val hasCaptions = !pb.stream?.captions.isNullOrEmpty()
    // the open tab: Description, Comments or (when asked for) Transcript
    var tab by remember(v.id) { mutableStateOf("desc") }
    // asked for from elsewhere (a time link in "at a glance", the transcript button of the player)
    LaunchedEffect(pb.transcriptAsked) {
        if (!pb.transcriptAsked) return@LaunchedEffect
        pb.transcriptAsked = false
        if (hasCaptions) tab = "transcript"
    }
    val shownTab = when {
        tab == "comments" && token == null -> "desc"
        tab == "transcript" && !hasCaptions -> "desc"
        else -> tab
    }
    val sorts = pb.details?.takeIf { it.commentsToken == token }?.commentSorts ?: emptyList()
    var sorted by remember(token) { mutableStateOf(token) }
    val cp = if (token != null) rememberPager(sorted, { YouTube.comments(sorted ?: "") }, { YouTube.comments(it) }) else null
    var filter by remember(v.id) { mutableStateOf("all") }
    val queue = pb.queue
    val boxed = queue.isNotEmpty() || (pb.list.size > 1 && pb.list.any { it.id == v.id })
    val hasRelated = !set.hideRelated || boxed
    val theaterOn by remember { app.store.settings.state.map { it.theater }.distinctUntilChanged() }.collectAsState(set.theater)
    val theater = theaterOn && !app.platform.touch && !app.platform.tv
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tallest = maxHeight * 0.78f
        // the Up Next column grows with the window (never so narrow that its rows are crushed, never so wide
        // that it squeezes the player); the video's side keeps the rest
        val sideW = (maxWidth * 0.32f).coerceIn(300.dp, 360.dp)
        val ratio = streamRatio(pb.stream)
        val mainList = rememberLazyListState()
        Column(Modifier.fillMaxSize()) {
            // theater mode (the desktop, T): the video across the window on black, all the rest under it
            if (theater) Box(Modifier.fillMaxWidth().heightIn(max = tallest).background(Color.Black), contentAlignment = Alignment.Center) {
                PlayerBox(app, size = Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = true))
            }
            Row(Modifier.fillMaxWidth().weight(1f)) {
                // left column: player, title, channel, pills, tabs and the open panel
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        Modifier.widthIn(max = 1080.dp).fillMaxWidth().let { if (!app.platform.touch) it.scrollBar(mainList) else it },
                        state = mainList,
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 48.dp),
                    ) {
                        if (!theater) item("player") {
                            val shape = Round(12.dp)
                            Box(Modifier.widthIn(max = tallest * ratio).fillMaxWidth().aspectRatio(ratio).clip(shape).border(1.dp, c.outlineVariant, shape)) {
                                PlayerBox(app, size = Modifier.fillMaxSize())
                            }
                        }
                        if (has("title")) item("title") { MinimalTitle(app, v) }
                        if (has("channel") || (v.channelId.isNotEmpty() && has("subscribe"))) item("channel") { MinimalChannel(app, v) }
                        item("actions") { MinimalActions(app, v) { tab = "transcript" } }
                        item("tabs") {
                            val n = pb.details?.takeIf { it.commentsToken == token }?.commentsCount.orEmpty().takeIf { !set.calm }.orEmpty()
                            val tabs = buildList {
                                add("desc" to tr("Description"))
                                if (token != null) add("comments" to (tr("Comments") + if (n.isEmpty()) "" else " ($n)"))
                                if (hasCaptions && shownTab == "transcript") add("transcript" to tr("Transcript"))
                            }
                            MinimalTabs(tabs, shownTab) { tab = it }
                        }
                        when (shownTab) {
                            "comments" -> {
                                if (sorts.size > 1) item("sorts") {
                                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        sorts.forEachIndexed { i, (title, t) ->
                                            val on = if (sorted == token) i == 0 else sorted == t
                                            MinChip(title, on) { sorted = if (i == 0) token else t }
                                        }
                                    }
                                }
                                if (cp != null && token != null) {
                                    if (cp.items.isEmpty() && cp.loading) items(4) { BoneComment() }
                                    if (cp.items.isEmpty() && cp.started && !cp.loading) item("cempty") { Empty(tr("No comments")) }
                                    items(cp.items, key = { "c" + it.id }) { MinimalCommentCard(app, it) }
                                    if (cp.next != null) item("cmore") {
                                        LaunchedEffect(cp.items.size, cp.next) { cp.loadMore() }
                                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                                    } else if (cp.failed != null) item("cretry") {
                                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                            TextButton(onClick = { cp.retry() }) { Text(tr("Try again")) }
                                        }
                                    }
                                }
                            }
                            "transcript" -> item("transcript") {
                                // its own list, so a fixed height in this one
                                Box(Modifier.fillMaxWidth().height(520.dp).padding(top = 16.dp)) { TranscriptPanel(app) { tab = "desc" } }
                            }
                            else -> {
                                if (has("views") || has("date") || has("description") || pb.chapters.isNotEmpty() || pb.videoMusic.isNotEmpty()) {
                                    item("desc") { MinimalDescription(app, v) }
                                }
                                pb.details?.takeIf { it.chatToken != null && !set.hideComments }?.let { d ->
                                    item("chat" + d.chatToken) { LiveChat(app, d.chatToken!!, d.chatReplay) }
                                }
                            }
                        }
                    }
                }
                if (hasRelated) MinimalSide(app, v, filter, { filter = it }, Modifier.width(sideW).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun MinimalTitle(app: AppState, v: Video) {
    SelectionContainer {
        Text(titleOf(v, app), fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp,
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 20.dp))
    }
}

@Composable
private fun MinimalChannel(app: AppState, v: Video) {
    val d = app.playback.details
    val lib by app.store.lib.state.collectAsState()
    val set = app.store.settings.value
    val hidden = set.hideUnder
    fun has(part: String) = part !in hidden
    val c = MaterialTheme.colorScheme
    val open = { if (v.channelId.isNotEmpty()) app.go(Screen.Channel(v.channelId, v.author)) }
    val avatar = d?.avatar?.ifEmpty { null } ?: v.avatar.ifEmpty { null } ?: lib.subs[v.channelId]?.thumb ?: ""
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (has("channel")) {
            Avatar(avatar, 40, Modifier.clickable { open() })
            Column(Modifier.weight(1f).padding(start = 12.dp).clickable { open() }) {
                Text(v.author, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!set.calm && has("subscribers") && !d?.subsText.isNullOrEmpty())
                    Text(d!!.subsText, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
        } else Spacer(Modifier.weight(1f))
        if (v.channelId.isNotEmpty() && has("subscribe")) SubscribeButton(v.channelId, v.author, d?.avatar?.ifEmpty { null } ?: v.avatar, app)
    }
}

/** a quiet pill: the grey box and hairline of the mock; [on] turns it into the light pill */
@Composable
private fun MinPill(icon: ImageVector, label: String = "", on: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = Round(50)
    val bg = if (on) c.primary else c.surfaceContainer
    val fg = if (on) c.onPrimary else c.onSurface
    Row(
        Modifier.height(40.dp).tvClickable(shape, sink = 0.94f, onClick = onClick).clip(shape).background(bg)
            .border(1.dp, if (on) c.primary else c.outlineVariant, shape).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = fg)
        if (label.isNotEmpty()) Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Like (with its count) and dislike, then the pills the Settings keep: watch later, save, share, download, transcript. */
@Composable
private fun MinimalActions(app: AppState, v: Video, onTranscript: () -> Unit) {
    val pb = app.playback
    val lib by app.store.lib.state.collectAsState()
    val set = app.store.settings.value
    val hidden = set.hideUnder
    fun has(part: String) = part !in hidden
    val liked = lib.likes.any { it.id == v.id }
    val disliked = v.id in lib.dislikes
    val saved = lib.wl.any { it.id == v.id }
    val calm = set.calm
    var pick by remember { mutableStateOf(false) }
    // the dislike count YouTube hides: Return YouTube Dislike's estimate
    var votes by remember(v.id) { mutableStateOf<Dislikes.Votes?>(null) }
    val showVotes = set.showDislikes && !calm
    if (showVotes) LaunchedEffect(v.id) { votes = Dislikes.votes(v.id) }
    LazyRow(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (has("likes")) {
            item {
                // YouTube's count; where the channel hides it, the estimate
                val n = pb.details?.likesText?.takeIf { !calm && it.any(Char::isDigit) }
                    ?: votes?.likes?.takeIf { showVotes && it > 0 }?.let(::compact) ?: pb.details?.likesText?.takeIf { !calm } ?: ""
                MinPill(if (liked) Sym.ThumbUp.fill else Sym.ThumbUp.outline, n.ifEmpty { tr("Like") }, on = liked) { vote(app.store, v, like = true) }
            }
            item {
                val d = votes?.dislikes?.takeIf { showVotes }
                MinPill(if (disliked) Sym.ThumbDown.fill else Sym.ThumbDown.outline, d?.let(::compact) ?: "", on = disliked) { vote(app.store, v, like = false) }
            }
        }
        if (has("later")) item { MinPill(if (saved) Sym.WatchLater.fill else Sym.WatchLater.outline, tr("Watch later"), on = saved) { app.store.setInList("wl", v, !saved) } }
        if (has("save")) item { MinPill(Sym.LibraryAdd.outline, tr("Save")) { pick = true } }
        if (has("share")) item { MinPill(Sym.Share.outline, tr("Share")) { app.share(v.title, app.videoLink(v.id)) } }
        // nearby devices: carry on with this video on the TV or the computer
        if (set.nearby && app.near.available) item {
            var open by remember { mutableStateOf(false) }
            MinPill(Sym.Cast.outline, tr("Other device")) { open = true }
            if (open) SendToDialog(app, v) { open = false }
        }
        if (has("download") && !v.live && app.platform.canDownload) item { MinimalDownload(app, v) }
        if (!pb.stream?.captions.isNullOrEmpty() && !app.platform.tv) item { MinPill(Sym.Transcript.outline, tr("Transcript")) { onTranscript() } }
    }
    if (pick) PlaylistPicker(v, app) { pick = false }
}

/** Download → the percentage while it saves → Downloaded (it plays without internet) */
@Composable
private fun MinimalDownload(app: AppState, v: Video) {
    val saved by app.offline.saved.collectAsState()
    val p = app.offline.progress[v.id]
    when {
        v.id in saved.items -> MinPill(Sym.DownloadDone.fill, tr("Downloaded"), on = true) { app.go(Screen.Downloads) }
        p != null -> MinPill(Sym.Downloading.outline, "${(p * 100).toInt()}%") { app.go(Screen.Downloads) }
        else -> MinPill(Sym.Download.outline, tr("Download")) { app.offline.asking = v }
    }
}

/** the tabs of the mock: plain labels over a hairline, the open one underlined in the text colour */
@Composable
private fun MinimalTabs(tabs: List<Pair<String, String>>, shown: String, onPick: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp).drawBehind {
            drawLine(c.outlineVariant, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())
        },
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        for ((key, label) in tabs) {
            val on = key == shown
            Box(
                Modifier.drawBehind {
                    if (on) drawLine(c.onSurface, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx())
                }.tvClickable(Round(4.dp), sink = 0.97f) { onPick(key) }.padding(top = 2.dp, bottom = 12.dp),
            ) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** a small pill for the recommendation filters: the chosen one filled with the text colour */
@Composable
internal fun MinChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = Round(50)
    Text(
        label, color = if (selected) c.surface else c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier.tvClickable(shape, sink = 0.94f, onClick = onClick).clip(shape)
            .background(if (selected) c.onSurface else c.surfaceContainer).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** the description card: views and date, the quality in mono, the text, then the chapters as time and name */
@Composable
private fun MinimalDescription(app: AppState, v: Video) {
    val pb = app.playback
    val d = pb.details
    val set = app.store.settings.value
    val calm = set.calm
    val hidden = set.hideUnder
    fun has(part: String) = part !in hidden
    var open by remember(v.id) { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    val viewsText = d?.viewsText?.takeIf { it.isNotEmpty() } ?: v.views.takeIf { it > 0 }?.let { tr("{n} views").replace("{n}", compact(it)) } ?: ""
    val line = listOfNotNull(
        viewsText.takeIf { !calm && has("views") },
        d?.publishedText?.takeIf { has("date") },
    ).filter { it.isNotEmpty() }.joinToString(" · ")
    val desc = pb.stream?.description?.takeIf { has("description") } ?: ""
    val fmt = pb.stream?.video?.firstOrNull { it.width > 0 && it.height > 0 }
    val quality = fmt?.let { f ->
        (f.qualityLabel.ifEmpty { "${f.height}p" }) + (if (f.fps > 0) " · ${f.fps}fps" else "")
    }.orEmpty()
    val chapters = pb.chapters
    val shape = Round(12.dp)
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).clip(shape).background(c.surfaceContainerLow).border(1.dp, c.outlineVariant, shape)) {
        Column(
            Modifier.fillMaxWidth().let { if (open) it else it.clickable { open = true } }.padding(20.dp),
        ) {
            if (line.isNotEmpty() || quality.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (line.isNotEmpty()) Text(line, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (quality.isNotEmpty()) Text(quality, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace, maxLines = 1)
                }
                Spacer(Modifier.width(16.dp))
                // the red play badge and the channel name, as the mock
                Box(Modifier.size(width = 24.dp, height = 16.dp).clip(Round(6.dp)).background(c.primary)) {
                    Icon(Sym.PlayArrow.fill, null, Modifier.size(13.dp), tint = c.onPrimary)
                }
                Text("MYtube", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
            }
            if (desc.isNotEmpty()) {
                if (!open) {
                    // its links already marked, as on YouTube's website; a click beside them opens the rest
                    LinkedText(desc, app, Modifier.fillMaxWidth().padding(top = 12.dp), maxLines = 3, onTime = { s -> app.player.seekTo(s * 1000L) })
                    Box(
                        Modifier.padding(top = 8.dp).clip(Round(50)).background(c.surfaceContainerHighest)
                            .tvClickable(Round(50), sink = 0.95f) { open = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tr("...more"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = c.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                } else {
                    SelectionContainer {
                        LinkedText(desc, app, Modifier.fillMaxWidth().padding(top = 12.dp), onTime = { s -> app.player.seekTo(s * 1000L) })
                    }
                    Box(
                        Modifier.padding(top = 12.dp).clip(Round(50)).background(c.surfaceContainerHighest)
                            .tvClickable(Round(50), sink = 0.95f) { open = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tr("Show less"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = c.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
            }
        }
        if (chapters.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Chapters"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                chapters.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (ch in pair) ChapterPill(ch, active = ch == chapters.firstOrNull()) { app.player.seekTo(ch.startMs) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    // the songs YouTube names in the description (#491)
    if (pb.videoMusic.isNotEmpty()) MusicCards(app, Modifier.padding(top = 16.dp)) {}
}

/** a chapter pill of the description's Chapters: time in a dark badge, the title; the first is marked as active */
@Composable
private fun ChapterPill(ch: Chapter, active: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().tvClickable(Round(16.dp), sink = 0.95f, onClick = onClick)
            .clip(Round(16.dp))
            .background(if (active) c.surfaceContainerHighest else c.surfaceContainer)
            .then(if (active) Modifier.border(1.dp, c.primary, Round(16.dp)) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(width = 48.dp, height = 16.dp).clip(Round(4.dp)).background(c.onSurface), contentAlignment = Alignment.Center) {
                Text(durationMs(ch.startMs), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.surface, maxLines = 1,
                    fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(8.dp))
            Text(ch.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/** a comment in a card of its own, as the mock draws them: a rounded-2xl surface card, no border */
@Composable
private fun MinimalCommentCard(app: AppState, cm: Comment) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).clip(Round(16.dp)).background(c.surfaceContainer).padding(16.dp)) {
        CommentView(app, cm)
    }
}

/** how close a video is to what you watch and like, for the For You filter (as Home ranks its picks) */
private fun tasteScore(store: Store, v: Video): Double {
    val t = store.taste.value
    val toks = Learn.tokens(v.title)
    val ws = Learn.words(v.title).filter { it !in toks }
    val n = (toks.size + ws.size).coerceAtLeast(1).toDouble()
    val kw = (toks.sumOf { t.kw[it] ?: 0.0 } + 0.5 * ws.sumOf { t.kw[it] ?: 0.0 }) / sqrt(n)
    val sub = if (v.channelId in store.lib.value.subs) 0.5 else 0.0
    return (t.ch[v.channelId] ?: 0.0) * 0.5 + 0.6 * kw + sub
}

/** All / Related / For You as the Material 3 segmented pill bar (the Up Next card header carries it when boxed) */
@Composable
internal fun QueueFilterBar(filter: String, onFilter: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(Round(50)).background(c.surfaceContainerHighest).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((key, label) in listOf("all" to tr("All"), "related" to tr("Related"), "foryou" to tr("For You"))) {
            val on = key == filter
            Box(
                Modifier.weight(1f).height(30.dp).clip(Round(50)).then(if (on) Modifier.background(c.onSurface) else Modifier)
                    .tvClickable(Round(50), sink = 0.95f) { onFilter(key) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.surface else c.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

/** the right column: the Up Next card (which carries the All / Related / For You pills) over the related videos */
@Composable
private fun MinimalSide(app: AppState, v: Video, filter: String, onFilter: (String) -> Unit, modifier: Modifier = Modifier) {
    val pb = app.playback
    val set = app.store.settings.value
    val sideList = rememberLazyListState()
    val pages = pb.related
    val d = pb.details
    val queue = pb.queue
    val boxed = queue.isNotEmpty() || (pb.list.size > 1 && pb.list.any { it.id == v.id })
    val hidden = app.store.taste.value.hiddenChannels.toSet()
    val raw: List<Item> = pages?.items ?: d?.related.orEmpty()
    val items = raw.filter { !(app.noShorts && it is Video && it.short) && !(it is Video && it.channelId in hidden) }
    val videos = items.filterIsInstance<Video>()
    val shown: List<Item> = when {
        set.hideRelated -> emptyList()
        filter == "related" -> videos
        filter == "foryou" -> videos.sortedByDescending { tasteScore(app.store, it) }
        else -> items
    }
    Column(modifier.fillMaxHeight().padding(top = 16.dp)) {
        // without a queue box (just recommendations) the filter still sits above the list; with one, the box's header carries it
        if (!boxed && !set.hideRelated) QueueFilterBar(filter, onFilter, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(top = if (boxed) 0.dp else 8.dp).let { if (!app.platform.touch) it.scrollBar(sideList) else it },
            state = sideList,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp + BAR_ROOM, top = 4.dp, bottom = 32.dp),
        ) {
            if (boxed) item(key = "list") {
                ListBox(app, 96.dp, 480.dp,
                    filter = if (set.hideRelated) null else filter,
                    onFilter = if (set.hideRelated) null else onFilter,
                    compact = true)
            }
            if (!set.hideRelated) {
                if (pages == null) {
                    // the watch page didn't load, also after YouTube's own retries: a tap asks again, instead of grey rows for good
                    if (pb.detailsFailed) item(key = "pagefailed") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { pb.reloadDetails() }) { Text(tr("Try again")) }
                        }
                    } else items(4) { BoneVideo(false, 144.dp) }
                } else {
                    items(shown, key = { "r" + it.id }, contentType = { kindOf(it) }) {
                        when (it) {
                            is Video -> MinimalRelatedCard(app, it)
                            is Playlist -> PlaylistRow(it, app)
                            is Channel -> ChannelRow(it, app)
                        }
                    }
                    // reaching the end asks for the next page: on the app's scope, so scrolling away doesn't end the list
                    if (pages.next != null && filter == "all") item("relatedmore") {
                        LaunchedEffect(pages.items.size, pages.next) { app.scope.launch { pages.loadMore() } }
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                    }
                }
            }
        }
    }
}

/** a recommendation as the mock draws it: a 144 wide picture, two lines of title, the channel and views under */
@Composable
private fun MinimalRelatedCard(app: AppState, v: Video) {
    val calm = app.store.settings.value.calm
    val c = MaterialTheme.colorScheme
    val menu = remember { mutableStateOf(false) }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(Modifier.fillMaxWidth().hoverable(hover)) {
        Row(
            Modifier.fillMaxWidth().tvClickable(Round(8.dp), onLongClick = { menu.value = true }) { app.watch(v) }.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!app.store.settings.value.hideThumbs) Thumb(v, app, Modifier.width(144.dp), rounded = 6)
            Column(Modifier.weight(1f)) {
                Text(titleOf(v, app), fontSize = 14.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(v.details(app, calm), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
        // the card's menu: a quiet button over its top end once the pointer rests on it (as YouTube's website)
        if (hovered || menu.value) Box(Modifier.align(Alignment.TopEnd).background(c.background.copy(alpha = 0.85f), Round(50))) {
            VideoMenu(v, app, openState = menu)
        }
    }
}
