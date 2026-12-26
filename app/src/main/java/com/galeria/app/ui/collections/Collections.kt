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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.unit.sp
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
    onNewAlbum: () -> Unit = {},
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
                    Section("pinned", stringResource(R.string.pinned), collapsed, onToggle, onTitle = { onOpen(Page.PinnedList) },
                        action = stringResource(R.string.edit) to { onOpen(Page.PinnedList) }) {
                        // Measured on the recording: 120 dp tiles, 183 dp in the large layout.
                        val side = if (settings.collectionsLarge) 183.dp else 120.dp
                        if (settings.collectionsRows) Tiles(pinned.map { Triple(it.icon, it.title, it.page) }, locked = emptySet(), onOpen = onOpen)
                        else LazyRow(contentPadding = PaddingValues(horizontal = 17.dp), horizontalArrangement = Arrangement.spacedBy(8.5.dp)) {
                            items(pinned, key = { it.key }) { e ->
                                if (e.key == "map") MapTile(side, e.title) { onOpen(e.page) }
                                else CoverCard(e.cover, e.title, e.icon, badge = if (e.key == "fav") Sym.heartFill else null, side = side) { onOpen(e.page) }
                            }
                            item(key = "+") {
                                Box(
                                    Modifier.size(side).clip(RoundedCornerShape(16.dp)).background(p.fill).pressable { onOpen(Page.PinnedList) },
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
                // Like iPhone: always there, with "Create" and "No Albums Available" when there are none.
                "albums" -> item(key = "albums") {
                    // iPhone with no albums: "Create" sits in the empty card, not beside the title.
                    Section("albums", stringResource(R.string.albums), collapsed, onToggle, onTitle = if (albums.isNotEmpty()) ({ onOpen(Page.AllAlbums) }) else null,
                        action = if (albums.isEmpty()) null else stringResource(R.string.create) to onNewAlbum) {
                        if (albums.isEmpty()) EmptyCard(Sym.collections, stringResource(R.string.no_albums), stringResource(R.string.no_albums_sub), stringResource(R.string.create) to onNewAlbum)
                        else if (settings.collectionsRows) Tiles(albums.map { Triple(Sym.folder, it.name, it.page) }, locked = emptySet(), onOpen = onOpen)
                        else LazyRow(contentPadding = PaddingValues(horizontal = 17.dp), horizontalArrangement = Arrangement.spacedBy(8.5.dp)) {
                            items(albums, key = { it.key }) { a ->
                                CoverCard(a.cover, a.name, Sym.photo, count = a.count, onLongPress = { r -> onAlbumMenu(a, r) }, side = if (settings.collectionsLarge) 183.dp else 120.dp) { onOpen(a.page) }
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
private fun EmptyCard(icon: ImageVector, title: String, sub: String, action: Pair<String, () -> Unit>? = null) {
    val p = LocalPalette.current
    Box(
        Modifier.padding(horizontal = 17.dp).fillMaxWidth().heightIn(min = 156.dp)
            .background(if (p.dark) androidx.compose.ui.graphics.Color(0xFF1C1C1E) else androidx.compose.ui.graphics.Color(0xFFF2F2F7), RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Icon(icon, null, Modifier.align(Alignment.TopStart).size(26.dp), tint = p.secondaryLabel)
        // iPhone: the pill in the other top corner (28 dp, a lighter grey than the card).
        if (action != null) Text(
            action.first, style = Type.subheadSemibold, color = p.blue,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = 4.dp).height(28.dp).clip(RoundedCornerShape(14.dp))
                .background(if (p.dark) androidx.compose.ui.graphics.Color(0xFF2C2C2E) else androidx.compose.ui.graphics.Color(0xFFE5E5EA))
                .pressable(onClick = action.second).padding(horizontal = 15.dp).wrapContentHeight(Alignment.CenterVertically),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(top = 52.dp)) {
            Text(title, style = Type.headline, color = p.secondaryLabel)
            Text(sub, style = Type.subhead, color = p.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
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
private fun Section(
    id: String, title: String, collapsed: Set<String>, onToggle: (String) -> Unit, onTitle: (() -> Unit)? = null,
    /** iPhone's small pill beside the collapse button ("Edit" on Pinned, "Create" on Albums). */
    action: Pair<String, () -> Unit>? = null,
    content: @Composable () -> Unit,
) {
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
            if (action != null && !shut) Text(
                action.first, style = Type.subheadSemibold, color = p.blue,
                modifier = Modifier.padding(end = 10.dp).height(26.dp).clip(RoundedCornerShape(13.dp))
                    .background(if (p.dark) androidx.compose.ui.graphics.Color(0xFF1C1C1E) else androidx.compose.ui.graphics.Color(0xFFF2F2F7))
                    .pressable(onClick = action.second).padding(horizontal = 14.dp).wrapContentHeight(Alignment.CenterVertically),
            )
            val label = stringResource(if (shut) R.string.expand else R.string.collapse)
            // 26 dp, as measured on the iPhone recording.
            Box(
                Modifier
                    .size(26.dp)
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
    onLongPress: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    /** A symbol in the top corner (the heart on Favourites). */
    badge: ImageVector? = null,
    side: androidx.compose.ui.unit.Dp = 120.dp,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    var rect by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(
        Modifier
            .size(side)
            .clip(RoundedCornerShape(16.dp))
            // An empty collection is a plain grey tile, as on iPhone.
            .background(Brush.verticalGradient(if (p.dark) listOf(Color(0xFF48484A), Color(0xFF2C2C2E)) else listOf(Color(0xFFE5E5EA), Color(0xFFD1D1D6))))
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
        }
        if (badge != null && cover != null) Icon(badge, null, Modifier.align(Alignment.TopStart).padding(10.dp).size(22.dp), tint = Color.White)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 11.dp, end = 10.dp, bottom = 9.dp)) {
            com.galeria.app.ui.components.OneLineText(
                title, style = TileTitle.copy(shadow = if (cover != null) labelShadow else null),
                color = if (cover != null) Color.White else p.label,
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

/**
 * A tile's title, measured on the recording: "נשמרו לאחרונה" is 84.5 dp wide with letters 7.7 dp
 * tall, which is 12.5 sp in Android's Hebrew font (15 sp made it 99 dp and broke it in two).
 */
internal val TileTitle = Type.subheadSemibold.copy(fontSize = 12.5.sp, lineHeight = 16.sp)
