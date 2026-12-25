package com.galeria.app.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.galeria.app.R
import com.galeria.app.data.Media
import com.galeria.app.ui.components.Fmt
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.plural
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.components.rememberFmt
import com.galeria.app.ui.library.EmptyState
import com.galeria.app.ui.library.GridHandle
import com.galeria.app.ui.library.PhotoGrid
import com.galeria.app.ui.library.thumbModel
import com.galeria.app.ui.root.Album
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type
import java.util.Locale

/** Words each item answers to: month names (English + Hebrew), year, album, kind, file name. */
private fun words(m: Media, fmt: Fmt, e: com.galeria.app.data.SmartEntry?, kw: List<String> = emptyList()): List<String> {
    val key = fmt.monthKey(m.dateTaken)
    val month = key % 12 + 1
    val en = java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH).lowercase()
    val he = java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.FULL, Locale.forLanguageTag("he")).lowercase()
    return buildList {
        add(en); add(en.take(3)); add(he); add(fmt.month(month).lowercase())
        add((key / 12).toString())
        addAll(m.bucketName.lowercase().split(' ', '_', '-'))
        add(m.bucketName.lowercase())
        addAll(m.displayName.lowercase().substringBeforeLast('.').split(' ', '_', '-'))
        if (m.isVideo) addAll(listOf("video", "videos", "סרטון", "סרטונים"))
        else addAll(listOf("photo", "photos", "תמונה", "תמונות"))
        if (m.isScreenshot) addAll(listOf("screenshot", "screenshots", "צילום", "מסך", "צילומי"))
        if (m.isFavorite) addAll(listOf("favourite", "favourites", "favorite", "favorites", "מועדף", "מועדפים"))
        if (m.isPanorama) addAll(listOf("panorama", "פנורמה"))
        // Keywords added in Info.
        kw.forEach { k -> val low = k.lowercase(); add(low); addAll(low.split(' ')) }
        // What the phone understood in the photo: things (English + Hebrew) and text.
        if (e != null) {
            for (l in e.labels) {
                val low = l.lowercase()
                add(low); addAll(low.split(' '))
                com.galeria.app.data.SmartIndex.HE[l]?.let { h -> add(h); addAll(h.split(' ')) }
            }
            if (e.text.isNotEmpty()) e.text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.take(120).forEach { add(it) }
        }
    }
}

fun searchLibrary(
    lib: List<Media>, query: String, fmt: Fmt, smart: Map<Long, com.galeria.app.data.SmartEntry> = emptyMap(),
    keywords: Map<Long, List<String>> = emptyMap(),
): List<Media> {
    val toks = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (toks.isEmpty()) return emptyList()
    return lib.filter { m ->
        val w = words(m, fmt, smart[m.id], keywords[m.id].orEmpty())
        toks.all { t -> w.any { it.startsWith(t) } }
    }
}

@Composable
fun SearchScreen(
    library: List<Media>,
    albums: List<Album>,
    query: String,
    recent: List<String>,
    viewed: List<Media>,
    handle: GridHandle,
    topPadding: Dp,
    bottomPadding: Dp,
    onQuery: (String) -> Unit,
    onClearRecent: () -> Unit,
    onOpen: (List<Media>, Media, Rect?) -> Unit,
    onOpenPage: (com.galeria.app.ui.root.Page) -> Unit = {},
    smart: Map<Long, com.galeria.app.data.SmartEntry> = emptyMap(),
    /** Search by meaning (photos that look like the words), best first. */
    semantic: (suspend (String, List<Media>) -> List<Media>)? = null,
) {
    val p = LocalPalette.current
    val fmt = rememberFmt()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val overlays = com.galeria.app.ui.components.LocalOverlays.current
    val keywords = remember(query) { com.galeria.app.ui.viewer.Keywords.all(ctx) }
    // Worked out off the main thread (a big library has tens of thousands of photos): words, dates and
    // things first, then photos that match by meaning, best first.
    val found by androidx.compose.runtime.produceState<Pair<String, List<Media>>?>(null, library, query, fmt, smart) {
        if (query.isBlank()) { value = query to emptyList(); return@produceState }
        kotlinx.coroutines.delay(90)
        val words = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { searchLibrary(library, query, fmt, smart, keywords) }
        value = query to words
        // Meaning search once typing pauses (each look costs the words model a moment).
        kotlinx.coroutines.delay(260)
        val meaning = semantic?.let { f -> runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { f(query, library) } }.getOrDefault(emptyList()) }.orEmpty()
        if (meaning.isNotEmpty()) value = query to (meaning + words).distinctBy { it.id }
    }
    val results = found?.second.orEmpty()
    val searched = found?.first == query
    val hebrew = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language.let { it == "iw" || it == "he" }
    // iPhone: "Some results may not appear ⓘ" while the phone is still looking through the photos.
    val stillIndexing = remember(library.size, smart.size) { smart.size < library.count { !it.isVideo } * .98f }
    val indexNote = stringResource(R.string.search_indexing_more)
    val note: @Composable () -> Unit = {
        if (stillIndexing) Row(
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).pressable { overlays.toast(indexNote) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Sym.info, null, Modifier.size(16.dp), tint = p.blue)
            Text(stringResource(R.string.search_indexing), style = Type.subhead, color = p.secondaryLabel, modifier = Modifier.padding(start = 6.dp))
        }
    }
    if (query.isNotBlank()) {
        val matchedAlbums = remember(albums, query) { albums.filter { a -> query.trim().lowercase().split(Regex("\\s+")).all { t -> a.name.lowercase().contains(t) } } }
        var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        val tabs: @Composable () -> Unit = {
            Column {
                note()
                ResultTabs(
                    listOf(stringResource(R.string.photos_tab, results.size), stringResource(R.string.collections_tab, matchedAlbums.size)),
                    tab,
                ) { tab = it }
            }
        }
        if (tab == 1) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = topPadding, bottom = bottomPadding)) {
                tabs()
                if (matchedAlbums.isEmpty()) {
                    if (searched) Text(stringResource(R.string.no_results), style = Type.title3, color = p.label, modifier = Modifier.fillMaxWidth().padding(top = 120.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                } else matchedAlbums.forEach { a ->
                    Row(Modifier.fillMaxWidth().pressable { onOpenPage(a.page) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(p.placeholder)) {
                            a.cover?.let { com.galeria.app.ui.components.ThumbImage(it, 200, Modifier.fillMaxSize()) }
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(a.name, style = Type.body, color = p.label)
                            Text("${a.count}", style = Type.subhead, color = p.secondaryLabel)
                        }
                    }
                }
            }
        } else if (results.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(top = topPadding)) {
                tabs()
                if (searched) Box(Modifier.weight(1f)) { EmptyState(stringResource(R.string.no_results), stringResource(R.string.no_results_sub)) }
            }
        } else {
            PhotoGrid(
                items = results,
                handle = handle,
                columns = 3,
                aspect = false,
                topPadding = topPadding,
                bottomPadding = bottomPadding,
                selecting = false,
                selected = emptySet(),
                hiddenId = null,
                onOpen = { m, r -> onOpen(results, m, r) },
                onToggle = {},
                header = {
                    Column {
                        tabs()
                        Text(
                            plural(R.plurals.results, results.size), style = Type.headline, color = p.label,
                            modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 10.dp),
                        )
                    }
                },
            )
        }
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding, bottom = bottomPadding)
    ) {
        note()
        if (viewed.isNotEmpty()) {
            // iPhone: "Recents", with Recently Viewed as a collection.
            SectionTitle(stringResource(R.string.recents))
            Box(
                Modifier
                    .padding(horizontal = 20.dp)
                    .size(124.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.placeholder)
                    .pressable { onOpenPage(com.galeria.app.ui.root.Page.RecentlyViewed) }
            ) {
                com.galeria.app.ui.components.ThumbImage(viewed.first(), 320, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent, 1f to Color.Black.copy(alpha = .55f))))
                Text(
                    stringResource(R.string.recently_viewed),
                    style = Type.subheadSemibold.copy(shadow = Shadow(Color.Black.copy(alpha = .4f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f)),
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                )
            }
            Box(Modifier.height(26.dp))
        }
        if (recent.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle(stringResource(R.string.recent_searches)) }
                Text(stringResource(R.string.clear), style = Type.subhead, color = p.blue, modifier = Modifier.pressable(onClick = onClearRecent).padding(bottom = 10.dp))
            }
            Chips(recent.map { it to it }, onQuery)
            Box(Modifier.height(26.dp))
        }
    }
}

/** iPhone's "Photos (2) | Collections (0)" switch over the results. */
@Composable
private fun ResultTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(44.dp).background(p.fill, RoundedCornerShape(22.dp)).padding(3.dp)
    ) {
        val w = maxWidth / labels.size
        val x by androidx.compose.animation.core.animateDpAsState(w * selected, androidx.compose.animation.core.spring(dampingRatio = .8f, stiffness = 500f), label = "seg")
        Box(Modifier.offset(x = x).size(w, maxHeight).background(if (p.dark) Color(0xFF636366).copy(alpha = .55f) else Color.White, RoundedCornerShape(20.dp)))
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, l ->
                Box(Modifier.weight(1f).fillMaxHeight().pressable { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Text(l, style = if (i == selected) Type.subheadSemibold else Type.subhead, color = p.label, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = Type.title2, color = LocalPalette.current.label, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(chips: List<Pair<String, String>>, onQuery: (String) -> Unit) {
    val p = LocalPalette.current
    FlowRow(
        Modifier.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        chips.forEach { (label, q) ->
            Row(
                Modifier
                    .height(38.dp)
                    .background(p.fill, RoundedCornerShape(19.dp))
                    .pressable { onQuery(q) }
                    .padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(Sym.search, null, Modifier.size(15.dp), tint = p.secondaryLabel)
                Text(label, style = Type.subhead.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = p.label)
            }
        }
    }
}
