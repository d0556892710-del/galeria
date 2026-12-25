package com.galeria.app.ui.viewer

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.galeria.app.R
import com.galeria.app.data.Media
import com.galeria.app.data.Places
import com.galeria.app.ui.components.LocalOverlays
import com.galeria.app.ui.components.PromptSpec
import com.galeria.app.ui.components.ThumbImage
import com.galeria.app.ui.components.duration
import com.galeria.app.ui.components.onRootRect
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.components.rememberFmt
import com.galeria.app.ui.root.Actions
import com.galeria.app.ui.root.LocalBridge
import com.galeria.app.ui.root.MoreActions
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Keywords on a photo, kept on the phone; Search finds photos by them. */
object Keywords {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("keywords", Context.MODE_PRIVATE)
    fun of(ctx: Context, id: Long): List<String> =
        prefs(ctx).getString(id.toString(), null)?.split('\u0001')?.filter { it.isNotBlank() } ?: emptyList()
    fun set(ctx: Context, id: Long, list: List<String>) {
        val clean = list.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        prefs(ctx).edit().apply { if (clean.isEmpty()) remove(id.toString()) else putString(id.toString(), clean.joinToString("\u0001")) }.apply()
    }
    fun all(ctx: Context): Map<Long, List<String>> = prefs(ctx).all.mapNotNull { (k, v) ->
        val id = k.toLongOrNull() ?: return@mapNotNull null
        id to (v as? String).orEmpty().split('\u0001').filter { it.isNotBlank() }
    }.toMap()
}

/**
 * The iPhone's Info: it sits under the photo (the photo slides up to make room), on the page itself,
 * in grey cards — caption, date with "Adjust", camera and file, exposure, a map with the place, keywords.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun InfoPanel(
    m: Media,
    actions: Actions,
    more: MoreActions,
    latLong: DoubleArray?,
    place: String?,
    scroll: ScrollState,
    bottomPad: Dp,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val bridge = LocalBridge.current
    val overlays = LocalOverlays.current
    val fmt = rememberFmt()
    val card = if (p.dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    var exif by remember(m.id) { mutableStateOf<ExifInfo?>(null) }
    LaunchedEffect(m.id, m.dateModified) { exif = withContext(Dispatchers.IO) { readExif(ctx, m, bridge.hasLocationAccess()) } }
    val prefs = remember { actions.captions() }
    var caption by remember(m.id) { mutableStateOf(prefs.getString(m.id.toString(), "") ?: "") }
    var keywords by remember(m.id) { mutableStateOf(Keywords.of(ctx, m.id)) }
    val editable = m.id > 0

    Column(
        modifier
            .fillMaxWidth()
            .background(p.background)
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (editable) Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).background(card, RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 13.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (caption.isEmpty()) Text(stringResource(R.string.add_caption), style = Type.body, color = p.tertiaryLabel)
            BasicTextField(
                value = caption,
                onValueChange = { caption = it; prefs.edit().putString(m.id.toString(), it).apply() },
                textStyle = Type.body.copy(color = p.label),
                cursorBrush = SolidColor(p.blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Date · name · camera · file · exposure
        Card(card) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.date_at, fmt.full(m.dateTaken), fmt.time(m.dateTaken)), style = Type.subheadSemibold, color = p.label)
                    Text(m.displayName.substringBeforeLast('.'), style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
                }
                if (editable) Text(
                    stringResource(R.string.change), style = Type.subhead, color = p.blue,
                    modifier = Modifier.padding(start = 12.dp).pressable { more.adjustDate(listOf(m)) },
                )
            }
            Sep()
            val e = exif
            val make = e?.make; val model = e?.model
            val device = listOfNotNull(make, model?.let { mo -> if (make != null && mo.startsWith(make, true)) mo.substring(make.length).trim() else mo })
                .joinToString(" ").trim()
            val format = when (val f = m.mime.substringAfter('/').uppercase()) { "QUICKTIME" -> "MOV"; "HEIF" -> "HEIC"; "X-MATROSKA" -> "MKV"; else -> f.take(5) }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        device.ifBlank { stringResource(if (m.isVideo) R.string.video else R.string.photo) },
                        style = Type.subheadSemibold, color = p.label, modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (format.isNotBlank()) Text(
                        format, style = Type.caption2, color = p.secondaryLabel,
                        modifier = Modifier.padding(start = 8.dp).background(p.fill, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
                val lens = e?.lens?.let { l -> cleanLens(l, model) }
                if (!lens.isNullOrBlank()) Text(lens, style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
                val mp = if (m.displayWidth > 0) (m.displayWidth.toLong() * m.displayHeight / 1_000_000.0) else 0.0
                val spec = buildList {
                    if (mp >= .95) add(stringResource(R.string.megapixels, mp.roundToInt()))
                    if (m.displayWidth > 0) add("${m.displayWidth} × ${m.displayHeight}")
                    if (m.size > 0) add(sizeText(ctx, m.size))
                    if (m.isVideo && m.duration > 0) add(duration(m.duration))
                }.joinToString(" • ") { "\u2066$it\u2069" } // each piece kept whole in Hebrew too
                if (spec.isNotBlank()) Text(spec, style = Type.footnote, color = p.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
            }
            if (!m.isVideo) {
                Sep()
                val cells = listOf(
                    e?.iso?.let { "ISO $it" },
                    e?.focal?.let { "${it.roundToInt()} mm" },
                    e?.ev?.let { if (it == 0.0) "0 ev" else "%+.1f ev".format(it) },
                    e?.fNumber?.let { "ƒ${"%.2f".format(it).trimEnd('0').trimEnd('.')}" },
                    e?.exposure?.let { if (it >= 1) "${it.roundToInt()} s" else "1/${(1 / it).roundToInt()} s" },
                )
                Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                    cells.forEachIndexed { i, c ->
                        if (i > 0) Box(Modifier.width(1.dp).height(18.dp).background(p.separator))
                        Text(
                            c?.let { "\u2066$it\u2069" } ?: "-", style = Type.footnote, color = p.secondaryLabel, textAlign = TextAlign.Center,
                            maxLines = 1, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Map with the place
        if (latLong != null) {
            var locRect by remember { mutableStateOf(Rect.Zero) }
            Card(card) {
                MapView(m, latLong, Modifier.fillMaxWidth().height(176.dp).pressable { bridge.openMaps(latLong[0], latLong[1]) })
                Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (place ?: "\u2066%.4f, %.4f\u2069".format(java.util.Locale.US, latLong[0], latLong[1])) + "  ›", style = Type.subhead, color = p.blue,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).pressable { bridge.openMaps(latLong[0], latLong[1]) },
                    )
                    if (editable) Text(
                        stringResource(R.string.change), style = Type.subhead, color = p.blue,
                        modifier = Modifier.padding(start = 12.dp).onRootRect { locRect = it }
                            .pressable { overlays.menu(locRect, more.locationMenu(listOf(m))) },
                    )
                }
            }
        }

        // Keywords
        if (editable) Card(card) {
            if (keywords.isNotEmpty()) {
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    keywords.forEach { k ->
                        Text(
                            "#$k", style = Type.subhead, color = p.label,
                            modifier = Modifier.background(p.fill, RoundedCornerShape(14.dp)).pressable {
                                keywords = keywords - k; Keywords.set(ctx, m.id, keywords)
                            }.padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            val title = stringResource(R.string.add_keywords); val hint = stringResource(R.string.keyword_hint); val add = stringResource(R.string.add)
            Text(
                title, style = Type.subhead, color = p.blue,
                modifier = Modifier.fillMaxWidth().pressable {
                    overlays.prompt(PromptSpec(title = title, placeholder = hint, confirm = add) { t ->
                        val words = t.split(',', '#').map { it.trim() }.filter { it.isNotEmpty() }
                        if (words.isNotEmpty()) { keywords = keywords + words; Keywords.set(ctx, m.id, keywords) }
                    })
                }.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

/** "523 ק״ב" / "1.2 מ״ב", in the app's language (decimal units, like iPhone). */
private fun sizeText(ctx: Context, bytes: Long): String {
    val kb = bytes / 1000.0
    return if (kb < 1000) ctx.getString(R.string.size_kb, kb.roundToInt().toString())
    else ctx.getString(R.string.size_mb, "%.1f".format(java.util.Locale.US, kb / 1000.0))
}

@Composable
private fun Card(color: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color), content = content)
}

@Composable
private fun Sep() {
    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(LocalPalette.current.separator))
}

/** "iPhone 14 front camera 2.71mm f/1.9" → "front camera", as the iPhone shows it. */
private fun cleanLens(lens: String, model: String?): String {
    var l = lens.trim()
    if (model != null && l.startsWith(model, true)) l = l.substring(model.length).trim()
    l = l.replace(Regex("""\s*[\d.]+\s*-?\s*[\d.]*\s*mm.*$""", RegexOption.IGNORE_CASE), "").trim()
    return l.ifBlank { lens.trim() }
}

/** A street map (dark at night) with the photo pinned on its place, like the iPhone's. */
@Composable
private fun MapView(m: Media, ll: DoubleArray, modifier: Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    BoxWithConstraints(modifier.background(if (p.dark) Color(0xFF2B2B2D) else Color(0xFFF2EFE9))) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.roundToPx() }; val h = with(density) { maxHeight.roundToPx() }
        val map by produceState<android.graphics.Bitmap?>(null, ll[0], ll[1], w, h, p.dark) {
            value = Places.map(ctx, ll[0], ll[1], w, h, p.dark)
        }
        map?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        // The photo, in a white frame with a little pointer, standing on the place.
        Column(Modifier.align(Alignment.Center).offset(y = (-30).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(54.dp).background(Color.White, RoundedCornerShape(10.dp)).padding(3.dp)) {
                ThumbImage(m, 160, Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)))
            }
            Canvas(Modifier.size(14.dp, 7.dp)) {
                val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close() }
                drawPath(path, Color.White)
            }
        }
        Text(
            "\u2066" + stringResource(R.string.map_credit) + "\u2069", style = Type.caption2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal),
            color = if (p.dark) Color.White.copy(alpha = .55f) else Color.Black.copy(alpha = .45f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
        )
    }
}

/** The ⓘ of the toolbar while Info is open: a filled white circle with a dark "i". */
@Composable
internal fun InfoFilled(size: Dp, tint: Color) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = center
        drawCircle(tint, r, c)
        val ink = if (tint.luminance() > .5f) Color.Black else Color.White
        drawCircle(ink, r * .135f, Offset(c.x, c.y - r * .45f))
        val w = r * .2f
        drawRoundRect(ink, Offset(c.x - w / 2f, c.y - r * .17f), Size(w, r * .7f), CornerRadius(w / 2f))
    }
}

private fun Color.luminance(): Float = .2126f * red + .7152f * green + .0722f * blue
