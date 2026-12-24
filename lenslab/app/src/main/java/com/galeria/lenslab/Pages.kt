package com.galeria.lenslab

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

/** Photo i (or a coloured stand-in when there are no photos or no permission). */
@Composable
private fun Tile(photos: List<Uri>, i: Int, modifier: Modifier) {
    if (photos.isNotEmpty()) {
        val ctx = LocalContext.current
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(photos[i % photos.size]).size(360).crossfade(false).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        val h1 = (i * 47f) % 360f
        val h2 = (h1 + 70f) % 360f
        Box(
            modifier.background(Brush.linearGradient(listOf(Color.hsv(h1, .62f, .92f), Color.hsv(h2, .75f, .55f)))),
            contentAlignment = Alignment.Center,
        ) {
            BasicText("${i + 1}", style = Type.title2.copy(color = Color.White))
        }
    }
}

@Composable
private fun Txt(s: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) =
    BasicText(s, modifier, style = style.copy(color = color))

/** Library: a square grid, newest at the bottom, running under the bar as on iPhone. */
@Composable
fun LibraryPage(photos: List<Uri>, pal: Pal, words: Words) {
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            reverseLayout = true,
            contentPadding = PaddingValues(top = status + 64.dp, bottom = nav + 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items((0 until if (photos.isEmpty()) 90 else photos.size).toList()) { i ->
                Tile(photos, i, Modifier.aspectRatio(1f))
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(status + 72.dp)
                .background(Brush.verticalGradient(listOf(pal.page.copy(alpha = .92f), pal.page.copy(alpha = 0f))))
        )
        Txt(words.library, Type.largeTitle, pal.label, Modifier.padding(top = status + 6.dp, start = 20.dp, end = 20.dp))
    }
}

@Composable
private fun Header(text: String, pal: Pal) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(text, Type.title2, pal.label, Modifier.weight(1f))
        Box(Modifier.size(34.dp).clip(CircleShape).background(pal.cell), contentAlignment = Alignment.Center) {
            Image(rememberVectorPainter(Sym.chevronDown), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(pal.accent))
        }
    }
}

@Composable
private fun Card(pal: Pal, height: Int, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(pal.cell)
    ) { content() }
}

@Composable
private fun Square(pal: Pal, label: String, icon: ImageVector?, photos: List<Uri>, i: Int) {
    Box(Modifier.size(132.dp).clip(RoundedCornerShape(22.dp)).background(pal.cell)) {
        if (photos.isNotEmpty() || icon == null) Tile(photos, i, Modifier.fillMaxSize())
        if (icon != null) {
            Image(rememberVectorPainter(icon), null, Modifier.padding(12.dp).size(22.dp), colorFilter = ColorFilter.tint(Color.White))
        }
        Txt(label, Type.headline, Color.White, Modifier.align(Alignment.BottomStart).padding(12.dp))
    }
}

/** Collections: big white headings and cards, like the iPhone screenshots. */
@Composable
fun CollectionsPage(photos: List<Uri>, pal: Pal, words: Words) {
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.fillMaxSize().background(pal.grouped),
        contentPadding = PaddingValues(top = status + 6.dp, bottom = nav + 110.dp),
    ) {
        item { Txt(words.collections, Type.largeTitle, pal.label, Modifier.padding(horizontal = 20.dp)) }
        item { Header(words.memories, pal) }
        item {
            Card(pal, 230) {
                if (photos.isNotEmpty()) Tile(photos, 3, Modifier.fillMaxSize())
                Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    Txt(words.noMemories, Type.headline, if (photos.isNotEmpty()) Color.White else pal.secondary)
                }
            }
        }
        item { Header(words.pinned, pal) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Square(pal, words.favourites, Sym.heartFill, photos, 5) }
                item { Square(pal, words.recentlySaved, null, photos, 8) }
                item { Square(pal, words.map, null, photos, 11) }
                item { Square(pal, words.trips, null, photos, 14) }
            }
        }
        item { Header(words.albums, pal) }
        item {
            Card(pal, 240) {
                Row(Modifier.fillMaxSize().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(photos, 17, Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(16.dp)))
                    Tile(photos, 20, Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(16.dp)))
                }
            }
        }
        item { Header(words.people, pal) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items((0 until 8).toList()) { i -> Tile(photos, 23 + i * 3, Modifier.size(96.dp).clip(CircleShape)) }
            }
        }
        item { Header(words.trips, pal) }
        item { Card(pal, 260) { Tile(photos, 30, Modifier.fillMaxSize()) } }
        item { Header(words.memories, pal) }
        item { Card(pal, 200) { Tile(photos, 33, Modifier.fillMaxSize()) } }
    }
}
