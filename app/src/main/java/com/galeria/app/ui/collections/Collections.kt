package com.galeria.app.ui.collections

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.galeria.app.R
import androidx.compose.foundation.combinedClickable
import com.galeria.app.ui.components.onRootRect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.galeria.app.data.AppSettings
import com.galeria.app.data.Media
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.library.thumbModel
import com.galeria.app.ui.root.Album
import com.galeria.app.ui.root.Page
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type

@Composable
fun CollectionsScreen(
    state: LazyListState,
    library: List<Media>,
    albums: List<Album>,
    tags: com.galeria.app.data.MediaTags,
    effects: Map<Long, com.galeria.app.data.LiveEffect>,
    settings: AppSettings,
    onAlbumMenu: (Album, androidx.compose.ui.geometry.Rect) -> Unit,
    vm: com.galeria.app.ui.root.AppViewModel,
    collapsed: Set<String>,
    onToggle: (String) -> Unit,
    onOpen: (Page) -> Unit,
    topPadding: Dp,
    bottomPadding: Dp,
) {
    val p = LocalPalette.current
    val memories by vm.memories.collectAsState()
    val pinnable = pinnableEntries(vm, library, albums, tags, effects, settings)
    val pinned = settings.pinned.mapNotNull { pinnable[it] }
    val types = mediaTypeEntries(library, tags, effects)
    val utils = utilityEntries(vm, library, settings)
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
        modifier = Modifier.fillMaxSize().background(p.background),
    ) {
        for (id in settings.sections) {
            if (id in settings.sectionsHidden) continue
            when (id) {
                "pinned" -> item(key = "pinned") {
                    Section("pinned", stringResource(R.string.pinned), collapsed, onToggle, onTitle = { onOpen(Page.PinnedList) }) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(pinned, key = { it.key }) { e ->
                                CoverCard(e.cover, e.title, if (e.key == "fav") Sym.heartFill else e.icon) { onOpen(e.page) }
                            }
                            item(key = "+") {
                                Box(
                                    Modifier.size(116.dp).clip(RoundedCornerShape(20.dp)).background(p.fill).pressable { onOpen(Page.PinnedList) },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Sym.plus, stringResource(R.string.add_to_pinned), Modifier.size(28.dp), tint = p.secondaryLabel) }
                            }
                        }
                    }
                }
                // Like iPhone, Memories is always there, with "No Memories Available" until there are some.
                "memories" -> item(key = "memories") {
                    val shown = if (settings.featured) memories.filter { it.id != "featured" } else emptyList()
                    Section("memories", stringResource(R.string.memories), collapsed, onToggle, onTitle = if (shown.isNotEmpty()) ({ onOpen(Page.MemoriesList) }) else null) {
                        if (shown.isEmpty()) EmptyCard(Sym.playRectangle, stringResource(R.string.no_memories), stringResource(R.string.no_memories_sub))
                        else LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(shown, key = { it.id }) { mem -> MemoryCard(mem) { onOpen(Page.Memory(mem.id, mem.title)) } }
                        }
                    }
                }
                "featured" -> item(key = "featured") {
                    val featured = if (settings.featured) memories.firstOrNull { it.id == "featured" } else null
                    Section("featured", stringResource(R.string.featured_photos), collapsed, onToggle, onTitle = featured?.let { f -> { onOpen(Page.Memory(f.id, f.title)) } }) {
                        if (featured == null) EmptyCard(Sym.sparkle, stringResource(R.string.no_featured), stringResource(R.string.no_featured_sub))
                        else LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(featured.items.take(12), key = { it.id }) { m ->
                                Box(Modifier.size(168.dp).clip(RoundedCornerShape(22.dp)).background(p.placeholder).pressable { onOpen(Page.Memory(featured.id, featured.title)) }) {
                                    com.galeria.app.ui.components.ThumbImage(m, 360, Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
                "recent" -> item(key = "recent") {
                    val fmt = com.galeria.app.ui.components.rememberFmt()
                    val days = remember(library) { recentDays(library) }
                    Section("recent", stringResource(R.string.recent_days), collapsed, onToggle) {
                        if (days.isEmpty()) EmptyCard(Sym.clock, stringResource(R.string.no_recent_days), stringResource(R.string.no_recent_days_sub))
                        else LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(days, key = { it.first }) { (day, cover) ->
                                val title = when {
                                    fmt.isToday(cover.dateTaken) -> stringResource(R.string.today)
                                    fmt.isYesterday(cover.dateTaken) -> stringResource(R.string.yesterday)
                                    else -> fmt.weekday(cover.dateTaken)
                                }
                                CoverCard(cover, title, Sym.photo) { onOpen(Page.Day(day, title)) }
                            }
                        }
                    }
                }
                "trips" -> item(key = "trips") {
                    Section("trips", stringResource(R.string.trips), collapsed, onToggle) {
                        EmptyCard(Sym.map, stringResource(R.string.no_trips), stringResource(R.string.no_trips_sub))
                    }
                }
                "albums" -> if (albums.isNotEmpty()) item(key = "albums") {
                    Section("albums", stringResource(R.string.albums), collapsed, onToggle, onTitle = { onOpen(Page.AllAlbums) }) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(albums, key = { it.key }) { a ->
                                CoverCard(a.cover, a.name, Sym.photo, count = a.count, onLongPress = { r -> onAlbumMenu(a, r) }) { onOpen(a.page) }
                            }
                        }
                    }
                }
                "media" -> item(key = "media") {
                    Section("media", stringResource(R.string.media_types), collapsed, onToggle, onTitle = { onOpen(Page.MediaTypesList) }) {
                        Tiles(types.map { Triple(it.icon, it.title, it.page) }, locked = emptySet(), onOpen = onOpen)
                    }
                }
                "utilities" -> item(key = "utilities") {
                    Section("utilities", stringResource(R.string.utilities), collapsed, onToggle, onTitle = { onOpen(Page.UtilitiesList) }) {
                        Tiles(
                            utils.map { Triple(it.icon, it.title, it.page) },
                            locked = if (settings.lockAlbums) setOf<Page>(Page.Hidden, Page.Deleted) else emptySet(),
                            onOpen = onOpen,
                        )
                    }
                }
            }
        }
        // iOS 26: a blue "Reorder" link at the end of Collections.
        item(key = "customize") {
            Text(
                stringResource(R.string.customize_reorder),
                style = Type.title3.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = p.blue,
                modifier = Modifier.padding(start = 20.dp, top = 2.dp, bottom = 10.dp).pressable { vm.customizing = true },
            )
        }
    }
}

/** iPhone's empty collection: a grey card, its symbol in the corner, a title and a line at the bottom. */
@Composable
private fun EmptyCard(icon: ImageVector, title: String, sub: String) {
    val p = LocalPalette.current
    Box(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().heightIn(min = 150.dp)
            .background(if (p.dark) androidx.compose.ui.graphics.Color(0xFF1C1C1E) else androidx.compose.ui.graphics.Color(0xFFF2F2F7), RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Icon(icon, null, Modifier.align(Alignment.TopEnd).size(24.dp), tint = p.tertiaryLabel)
        Column(Modifier.align(Alignment.BottomStart).padding(top = 48.dp)) {
            Text(title, style = Type.subheadSemibold, color = p.label)
            Text(sub, style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** The last days with photos (newest first, up to ten in the last two weeks), each with its cover. */
private fun recentDays(lib: List<Media>): List<Pair<Long, Media>> {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone).toEpochDay()
    return lib.asSequence()
        .map { java.time.Instant.ofEpochMilli(it.dateTaken).atZone(zone).toLocalDate().toEpochDay() to it }
        .filter { today - it.first in 0..13 }
        .groupBy({ it.first }, { it.second })
        .entries.sortedByDescending { it.key }.take(10)
        .map { (d, items) -> d to items.maxBy { it.dateTaken } }
}

@Composable
private fun Section(id: String, title: String, collapsed: Set<String>, onToggle: (String) -> Unit, onTitle: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    val shut = id in collapsed
    val rot by animateFloatAsState(if (shut) -90f else 0f, spring(dampingRatio = .7f, stiffness = 500f), label = "rot")
    Column(Modifier.fillMaxWidth().padding(bottom = 26.dp).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(start = 20.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.then(if (onTitle != null) Modifier.pressable(onClick = onTitle) else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                Text(title, style = Type.title2, color = p.label, maxLines = 1)
                // Only sections that open somewhere have the chevron, as on iPhone.
                if (onTitle != null) Icon(Sym.chevronForward, null, Modifier.padding(start = 4.dp, top = 1.dp).size(14.dp), tint = p.secondaryLabel.copy(alpha = .7f))
                }
            }
            val label = stringResource(if (shut) R.string.expand else R.string.collapse)
            Box(
                Modifier
                    .size(30.dp)
                    .background(p.fill, CircleShape)
                    .pressable(role = Role.Button) { onToggle(id) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Sym.chevronDown, null, Modifier.size(14.dp).graphicsLayer { rotationZ = rot }, tint = p.blue)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!shut) content()
    }
}

private val labelShadow = Shadow(Color.Black.copy(alpha = .35f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f)

@Composable
private fun CoverCard(
    cover: Media?, title: String, icon: ImageVector, count: Int? = null,
    onLongPress: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null, onClick: () -> Unit,
) {
    val p = LocalPalette.current
    var rect by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(
        Modifier
            .size(116.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(p.fill)
            .then(
                if (onLongPress == null) Modifier.pressable(onClick = onClick)
                else Modifier
                    .onRootRect { rect = it }
                    .combinedClickable(androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onLongClick = { onLongPress(rect) }, onClick = onClick)
            )
            .semantics { contentDescription = title }
    ) {
        if (cover != null) {
            com.galeria.app.ui.components.ThumbImage(cover, 320, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.45f to Color.Transparent, 1f to Color.Black.copy(alpha = .5f))))
        } else {
            Icon(icon, null, Modifier.align(Alignment.Center).size(34.dp), tint = p.secondaryLabel)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 11.dp, end = 10.dp, bottom = 9.dp)) {
            Text(
                title, style = Type.footnoteSemibold.copy(shadow = if (cover != null) labelShadow else null),
                color = if (cover != null) Color.White else p.label, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (count != null) Text(count.toString(), style = Type.caption1.copy(shadow = labelShadow), color = Color.White.copy(alpha = .85f))
        }
    }
}

@Composable
private fun Tiles(tiles: List<Triple<ImageVector, String, Page>>, locked: Set<Page>, onOpen: (Page) -> Unit) {
    val p = LocalPalette.current
    // iOS 26: columns of three rows that scroll sideways, each column about 60% of the screen.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val colW = maxWidth * .62f
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(tiles.chunked(3)) { col ->
                Column(Modifier.width(colW), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    col.forEach { (icon, title, page) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .background(p.fill.copy(alpha = p.fill.alpha * .75f), RoundedCornerShape(13.dp))
                                .pressable { onOpen(page) }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(icon, null, Modifier.size(20.dp), tint = p.label.copy(alpha = .8f))
                            Text(title, style = Type.subhead.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = p.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (page in locked) Icon(Sym.lock, null, Modifier.size(13.dp), tint = p.secondaryLabel)
                        }
                    }
                }
            }
        }
    }
}
