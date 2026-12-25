package com.galeria.app.ui.root

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.galeria.app.R
import com.galeria.app.data.Media
import com.galeria.app.ui.components.LocalOverlays
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.ThumbImage
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.library.selectionLabel
import com.galeria.app.ui.settings.IosSwitch
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * iPhone's share sheet: "1 Photo Selected · Location Included · Options ›", the photos, a row of
 * apps (most used first, then More), and the Photos actions under it.
 */
@Composable
fun ShareSheet(vm: AppViewModel, items: List<Media>, actions: Actions, more: MoreActions, onClose: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val bridge = LocalBridge.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val sheetBg = if (p.dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val group = if (p.dark) Color(0xFF2C2C2E) else Color.White
    var withLocation by remember { mutableStateOf(true) }
    // Location and its option only matter for photos (videos go as they are).
    val hasPhotos = remember(items) { items.any { !it.isVideo } }
    var options by remember { mutableStateOf(false) }
    val targets = remember(items) { bridge.shareTargets(items) }
    val appIcon = remember { runCatching { ctx.packageManager.getApplicationIcon(ctx.packageName).toBitmap(144, 144).asImageBitmap() }.getOrNull() }

    var drop by remember { mutableFloatStateOf(2400f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { androidx.compose.animation.core.animate(drop, 0f, animationSpec = spring(dampingRatio = .9f, stiffness = 340f)) { v, _ -> drop = v } }
    fun close(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch { androidx.compose.animation.core.animate(drop, 2600f, animationSpec = tween(240)) { v, _ -> drop = v }; onClose(); after() }
    }
    BackHandler { close() }
    fun send(t: ShareTarget?) = close { bridge.shareTo(items, t, withLocation) }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = (1f - drop / 1600f).coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = .4f)).pressable { close() }
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.8f)
                .offset { IntOffset(0, drop.roundToInt()) }
                .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp)).background(sheetBg)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 24.dp),
        ) {
            // Header
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp), verticalAlignment = Alignment.Top) {
                if (appIcon != null) Image(appIcon, null, Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(selectionLabel(items), style = Type.headline, color = p.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hasPhotos) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        if (withLocation) Icon(Sym.pin, null, Modifier.size(12.dp), tint = p.secondaryLabel)
                        Text(
                            stringResource(if (withLocation) R.string.location_included else R.string.no_location_shared),
                            style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    if (hasPhotos) Text(
                        stringResource(R.string.options) + "  ›", style = Type.subheadSemibold, color = p.label,
                        modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(group)
                            .pressable { options = !options }.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
                val closeLabel = stringResource(R.string.close)
                Box(
                    Modifier.size(36.dp).background(if (p.dark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA), CircleShape)
                        .pressable { close() }.semantics { contentDescription = closeLabel },
                    contentAlignment = Alignment.Center,
                ) { Icon(Sym.xmark, null, Modifier.size(15.dp), tint = p.label) }
            }
            if (options) {
                // Options: whether the photos go with their location.
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(group)
                        .pressable { withLocation = !withLocation }.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.location), style = Type.body, color = p.label, modifier = Modifier.weight(1f))
                    IosSwitch(withLocation)
                }
            }
            // The photos being sent
            LazyRow(
                Modifier.padding(top = 18.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items.take(30), key = { it.id }) { m ->
                    Box(Modifier.size(112.dp, 150.dp).clip(RoundedCornerShape(12.dp)).background(p.placeholder)) {
                        ThumbImage(m, 320, Modifier.fillMaxSize())
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(22.dp).background(Color.White, CircleShape).padding(2.dp).background(p.blue, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Sym.checkmark, null, Modifier.size(11.dp), tint = Color.White) }
                    }
                }
            }
            // Apps
            LazyRow(
                Modifier.padding(top = 20.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(targets.take(14), key = { it.pkg + "/" + it.cls }) { t ->
                    val icon = remember(t) { runCatching { t.icon?.toBitmap(144, 144)?.asImageBitmap() }.getOrNull() }
                    Column(Modifier.width(78.dp).pressable { send(t) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (icon != null) Image(icon, null, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
                        else Box(Modifier.size(60.dp).background(group, RoundedCornerShape(14.dp)))
                        Text(t.label, style = Type.caption1, color = p.label, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                item(key = "more") {
                    Column(Modifier.width(78.dp).pressable { send(null) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(60.dp).background(group, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Sym.ellipsis, null, Modifier.size(24.dp), tint = p.label)
                        }
                        Text(stringResource(R.string.more), style = Type.caption1, color = p.label, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            // Photos actions
            val single = items.singleOrNull()
            val rows = buildList<Pair<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>, () -> Unit>> {
                if (single != null) add((ctx.getString(R.string.copy) to Sym.docOnDoc) to { close { bridge.copy(single); overlays.toast(ctx.getString(R.string.copied)) } })
                add((ctx.getString(R.string.add_to_album) to Sym.photo) to { close { more.addToAlbum(items) } })
                if (items.all { it.id > 0 && it.hiddenFile == null }) {
                    add((ctx.getString(R.string.duplicate) to Sym.duplicate) to { close { items.forEach { actions.duplicate(it) } } })
                    add((ctx.getString(R.string.hide) to Sym.eyeSlash) to { close { actions.hide(items) } })
                }
                if (single != null && !single.isVideo) add((ctx.getString(R.string.use_as_wallpaper) to Sym.wallpaper) to {
                    close { overlays.menu(androidx.compose.ui.geometry.Rect(0f, 900f, 1080f, 1000f), more.wallpaperMenu(single)) }
                })
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(group)) {
                rows.forEachIndexed { i, (lab, action) ->
                    if (i > 0) Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(.5.dp).background(p.separator))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 50.dp).pressable(onClick = action).padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(lab.first, style = Type.body, color = p.label, modifier = Modifier.weight(1f))
                        Icon(lab.second, null, Modifier.size(21.dp), tint = p.label)
                    }
                }
            }
        }
    }
}
