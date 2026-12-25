package com.galeria.app.ui.collections

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.galeria.app.R
import com.galeria.app.data.Locations
import com.galeria.app.data.Media
import com.galeria.app.data.Places
import com.galeria.app.glass.Backdrop
import com.galeria.app.glass.backdropSource
import com.galeria.app.ui.components.GlassIconButton
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.root.AppViewModel
import com.galeria.app.ui.root.ViewerCtx
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

/** Web-map pixel of a place at [zoom] with 512-px tiles (as Places.map draws them). */
private fun project(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
    val n = (1 shl zoom) * 512.0
    val latR = lat * PI / 180.0
    return (lon + 180.0) / 360.0 * n to (1.0 - ln(tan(latR) + 1.0 / cos(latR)) / PI) / 2.0 * n
}

/**
 * iPhone's Map tile in Pinned: the map of where the photos were taken (the bulk of them), with the
 * title in the corner like the other tiles. Offline and with nothing cached: the grey tile.
 */
@Composable
fun MapTile(side: Dp, title: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val located by Locations.located.collectAsState()
    val px = with(LocalDensity.current) { side.roundToPx() }
    val frame = remember(located) { Locations.frame(located.values) }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(frame, p.dark, px) {
        // iPhone's tile shows the region (the coast from Netanya to Tel Aviv), not the street,
        // even when the photos are all in one town: no closer than zoom 8.
        bmp = Places.map(ctx, frame.lat, frame.lon, px, px, p.dark, frame.zoomFor(px, px, 3, 8))
    }
    Box(
        Modifier
            .size(side)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(if (p.dark) listOf(Color(0xFF48484A), Color(0xFF2C2C2E)) else listOf(Color(0xFFE5E5EA), Color(0xFFD1D1D6))))
            .pressable(onClick = onClick)
            .semantics { contentDescription = title }
    ) {
        bmp?.let {
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.5f to Color.Transparent, 1f to Color.Black.copy(alpha = .45f))))
        }
        com.galeria.app.ui.components.OneLineText(
            title, style = Type.subheadSemibold, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 11.dp, end = 10.dp, bottom = 9.dp),
        )
    }
}

/**
 * The Map page: the map of the library's places, with a photo on each group of nearby places (the
 * number of photos on it when more than one). A tap opens those photos.
 */
@Composable
fun MapPage(vm: AppViewModel, backdrop: Backdrop, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val lib by vm.visible.collectAsState()
    val located by Locations.located.collectAsState()
    Box(Modifier.fillMaxSize().background(if (p.dark) Color(0xFF2B2B2D) else Color(0xFFF2EFE9))) {
        BoxWithConstraints(Modifier.fillMaxSize().backdropSource(backdrop)) {
            val w = constraints.maxWidth; val h = constraints.maxHeight
            val frame = remember(located) { Locations.frame(located.values) }
            val zoom = remember(frame, w, h) { frame.zoomFor(w, h, 2, 15) }
            var bmp by remember { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(frame, zoom, p.dark, w, h) { bmp = Places.map(ctx, frame.lat, frame.lon, w, h, p.dark, zoom) }
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            // Photos grouped on a grid of 64 dp, each group shown at the middle of its places.
            val byId = remember(lib) { lib.associateBy { it.id } }
            val cell = with(density) { 64.dp.toPx() }
            val groups = remember(located, byId, zoom, w, h, frame) {
                val (cx, cy) = project(frame.lat, frame.lon, zoom)
                val left = cx - w / 2.0; val top = cy - h / 2.0
                located.entries.mapNotNull { (id, ll) -> byId[id]?.let { m -> val (x, y) = project(ll[0], ll[1], zoom); Triple(m, x - left, y - top) } }
                    .filter { it.second in 0.0..w.toDouble() && it.third in 0.0..h.toDouble() }
                    .groupBy { (it.second / cell).toInt() to (it.third / cell).toInt() }
                    .values.map { g -> Triple(g.map { it.first }.sortedBy { it.dateTaken }, g.map { it.second }.average(), g.map { it.third }.average()) }
            }
            val pin = 54.dp
            val pinPx = with(density) { pin.toPx() }
            for ((items, x, y) in groups) {
                val cover = items.lastOrNull { it.isFavorite } ?: items.last()
                Box(
                    Modifier
                        .offset { IntOffset((x - pinPx / 2).roundToInt(), (y - pinPx / 2).roundToInt()) }
                        .size(pin)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(2.5.dp)
                        .clip(RoundedCornerShape(9.5.dp))
                        .pressable { vm.openViewer(items, items.size - 1, null, ViewerCtx.Page) }
                ) {
                    com.galeria.app.ui.components.ThumbImage(cover, 160, Modifier.fillMaxSize())
                    if (items.size > 1) Text(
                        items.size.toString(), style = Type.caption1Semibold, color = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).background(Color(0xFF007AFF), RoundedCornerShape(50)).padding(horizontal = 5.dp),
                    )
                }
            }
            if (located.isEmpty()) Text(
                stringResource(R.string.map_no_places), style = Type.subhead, color = p.secondaryLabel,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(backdrop, Sym.chevronBack, stringResource(R.string.back), onBack)
            Text(stringResource(R.string.map), style = Type.headline, color = p.label, modifier = Modifier.padding(start = 12.dp))
        }
    }
}
