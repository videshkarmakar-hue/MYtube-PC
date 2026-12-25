package app.mytube.ui

import app.mytube.engine.Channel
import app.mytube.engine.YouTube
import app.mytube.rec.Learn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/**
 * First open, right after the language: two quiet steps — what the user's niche / favourite
 * kinds of videos are, then channels to favourite (subscribe to) based on those picks or a
 * search. Finished once, then [Settings.welcomed] keeps it out of the way on later opens;
 * Settings → Home page → Your interests opens the topic step again any time.
 */
@Composable
fun FirstRun(app: AppState) {
    var step by remember { mutableStateOf(0) }
    val picked = remember { mutableStateListOf<String>() }
    val scroll = rememberScrollState()
    LaunchedEffect(step) { scroll.scrollTo(0) }
    val scope = rememberCoroutineScope()
    fun finish() {
        Learn.pickTopics(app.store, picked.toList())
        app.rec.clearCache()
        HomeCtl.changed()
        app.store.settings.update { it.copy(welcomed = true) }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).verticalScroll(scroll).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Logo(Modifier.padding(bottom = 16.dp))
            // discreet progress: two dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..1) Box(
                    Modifier.size(if (i == step) 22.dp else 8.dp, 8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (i == step) accent else MaterialTheme.colorScheme.surfaceVariant)
                )
            }
            Spacer(Modifier.height(24.dp))
            if (step == 0) {
                NicheStep(app, picked, onNext = { step = 1 })
            } else {
                FavouritesStep(
                    app,
                    topics = picked.toList(),
                    onBack = { step = 0 },
                    onFinish = { finish() },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NicheStep(app: AppState, picked: MutableList<String>, onNext: () -> Unit) {
    var custom by remember { mutableStateOf("") }
    val extras = remember { mutableStateListOf<String>() }
    fun addCustom() {
        val t = custom.trim().take(40)
        if (t.isNotEmpty() && t !in picked && t !in extras && t.lowercase() !in app.rec.topics.map { it.lowercase() }) {
            extras.add(t)
            picked.add(t)
        }
        custom = ""
    }
    Text(tr("What's your niche?"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        tr("Pick the kind of videos you like, or type your own. This starts your recommendations on this device - nothing leaves it."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
    )
    OutlinedTextField(
        custom,
        { custom = it },
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(tr("Your niche, hobby or favourite topic")) },
        placeholder = { Text(tr("e.g. science, cooking, indie games, cricket…")) },
        trailingIcon = {
            if (custom.isNotBlank()) TextButton(onClick = { addCustom() }) { Text(tr("Add")) }
        },
    )
    FlowRow(
        Modifier.padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (t in extras + app.rec.topics) {
            val on = t in picked
            FilterChip(on, onClick = { if (on) picked.remove(t) else picked.add(t) }, label = { Text(if (t in extras) t else tr(t)) })
        }
    }
    Row(Modifier.padding(top = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onNext) { Text(tr("Skip for now")) }
        Spacer(Modifier.widthIn(min = 8.dp))
        Button(onClick = { addCustom(); onNext() }, enabled = picked.isNotEmpty()) { Text(tr("Next")) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavouritesStep(
    app: AppState,
    topics: List<String>,
    onBack: () -> Unit,
    onFinish: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val subs by app.store.lib.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var suggestions by remember { mutableStateOf(emptyList<Channel>()) }
    var searched by remember { mutableStateOf(emptyList<Channel>()) }
    var searchedFor by remember { mutableStateOf("") }

    LaunchedEffect(topics) {
        loading = true
        val found = mutableListOf<Channel>()
        for (q in topics.take(3)) {
            runCatching {
                YouTube.search(q, YouTube.Filter.CHANNELS).items.filterIsInstance<Channel>().take(4)
            }.getOrDefault(emptyList()).let { found.addAll(it) }
        }
        suggestions = found.distinctBy { it.id }.take(12)
        loading = false
    }
    fun searchChannels() {
        val q = query.trim()
        if (q.isEmpty() || searching) return
        searching = true
        scope.launch {
            searched = runCatching {
                YouTube.search(q, YouTube.Filter.CHANNELS).items.filterIsInstance<Channel>().take(10)
            }.getOrDefault(emptyList())
            searchedFor = q
            searching = false
        }
    }
    fun toggle(c: Channel) = app.store.subscribe(c.id, c.name, c.avatar, c.id !in subs.subs)

    Text(tr("Favourite channels"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        tr("Subscribe to channels you want to see first. You can change these any time."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
    )
    // own channel search, for a niche the suggestions don't cover
    OutlinedTextField(
        query,
        { query = it; if (it.isBlank()) searched = emptyList() },
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(tr("Search for a channel")) },
        trailingIcon = { if (query.isNotBlank()) TextButton(onClick = { searchChannels() }) { Text(tr("Search")) } },
    )
    Spacer(Modifier.height(16.dp))
    if (loading || searching) {
        CircularProgressIndicator(Modifier.size(28.dp))
    } else {
        val list = if (searched.isNotEmpty() && query.trim() == searchedFor) searched else suggestions
        if (list.isEmpty()) {
            Text(tr("No channels to suggest yet. Search above, or finish and pick them as you watch."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
        } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (searched.isNotEmpty() && query.trim() == searchedFor) tr("Search results") else tr("Suggested for you"),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp),
            )
            for (c in list) {
                val on = c.id in subs.subs
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (c.avatar.isNotEmpty()) AsyncImage(c.avatar, null, Modifier.size(40.dp).clip(CircleShape))
                    else Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(c.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        if (c.subsText.isNotEmpty()) Text(c.subsText, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    TextButton(onClick = { toggle(c) }) { Text(if (on) tr("Subscribed") else tr("Subscribe")) }
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text(tr("Back")) }
        TextButton(onClick = { importFile(app) { ok -> if (ok) onFinish() } }) { Text(tr("Import subscriptions")) }
        Spacer(Modifier.weight(1f))
        Button(onClick = onFinish) { Text(tr("Start watching")) }
    }
}
