package com.galeria.app.ui.library

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.galeria.app.glass.FittedGlass
import com.galeria.app.glass.GlassStyle
import com.galeria.app.glass.LensLift
import com.galeria.app.glass.SystemLens
import com.galeria.app.glass.swellWith
import com.galeria.app.glass.lens.LayerRecorder
import com.galeria.app.glass.lens.LensSelector
import com.galeria.app.glass.lens.lensColors
import com.galeria.app.glass.lens.recordInto
import com.galeria.app.glass.lensSubscribe
import com.galeria.app.glass.lensUnder
import com.galeria.app.R
import com.galeria.app.glass.Backdrop
import com.galeria.app.ui.components.GlassSurface
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.root.Tab
import com.galeria.app.ui.root.Zoom
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type
import kotlinx.coroutines.delay

enum class DockMode { Expanded, Compact, Search }

/**
 * The iOS 26 tab bar. Expanded: Library | Collections + Search. Compact (after scrolling up in the
 * library): the current tab shrinks into a circle and Years / Months / All slides in. Search: the
 * search circle grows into a field.
 */
@Composable
fun Dock(
    backdrop: Backdrop?,
    mode: DockMode,
    tab: Tab,
    zoom: Zoom,
    query: String,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onTab: (Tab) -> Unit,
    onExpand: () -> Unit,
    onZoom: (Zoom) -> Unit,
    onSearchOpen: () -> Unit,
    onSearchClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val spec = spring<Float>(dampingRatio = .8f, stiffness = 420f)
    val compactP by animateFloatAsState(if (mode == DockMode.Compact) 1f else 0f, spec, label = "compact")
    val searchP by animateFloatAsState(if (mode == DockMode.Search) 1f else 0f, spec, label = "search")
    val shrink = maxOf(compactP, searchP)
    // Sizes measured on the iPhone recording (440 pt screen, scaled to the width of this one):
    // full bar 65 tall, tabs 198 wide, side margins 22; compact 50 tall, margins 29.5, gaps 14.8.
    BoxWithConstraints(modifier.fillMaxWidth().height(65.dp).padding(horizontal = lerp(22.dp, 29.5.dp, compactP * (1f - searchP))), contentAlignment = Alignment.Center) {
        val w = maxWidth
        val gap = lerp(10.dp, 14.8.dp, compactP * (1f - searchP))
        // Searching (as on iPhone): the tabs fold away, the field takes the width and ✕ sits at its end.
        val tabsW = lerp(lerp(198.dp, 50.dp, compactP), 0.dp, searchP)
        val tabsH = lerp(65.dp, 50.dp, shrink)
        val circle = lerp(65.dp, 50.dp, shrink)
        val gap1 = lerp(gap, 0.dp, searchP)
        val gap2 = lerp(gap, 0.dp, searchP)
        val gap3 = lerp(0.dp, gap, searchP)
        val closeW = lerp(0.dp, 50.dp, searchP)
        val searchW = lerp(circle, w - closeW - gap, searchP)
        val accW = (w - tabsW - gap1 - searchW - gap2 - gap3 - closeW).coerceAtLeast(0.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            // ---- tabs ----
            // The bar's glass is recorded so the lens can show it under the glass; the tabs and the
            // lens are drawn over it by the LensSelector (never inside the glass, or it would see itself).
            val barRec = remember { LayerRecorder() }
            val barLift = remember { LensLift() }
            if (tabsW > .5.dp) Box(Modifier.width(tabsW).height(tabsH)) {
                GlassSurface(backdrop, Modifier.fillMaxSize().swellWith(barLift, FittedGlass.BAR_GROW).recordInto(barRec), RoundedCornerShape(50), lift = barLift) {
                    if (shrink > .01f) {
                        val label = stringResource(R.string.show_tab_bar)
                        // Over the photos iPhone's blue takes their light and turns cyan, as in the bubble.
                        val iconBlue = if (p.dark && !GlassStyle.before && tab == Tab.Library && zoom == Zoom.All) Color(0xFF4ACDE8) else p.blue
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = shrink }
                                .pressable(role = Role.Button) { if (mode == DockMode.Search) onSearchClose() else onExpand() }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (tab == Tab.Library) Sym.library else Sym.collections, null, Modifier.size(width = 26.dp, height = 23.dp), tint = iconBlue)
                        }
                    }
                }
                if (shrink < .99f) {
                    LibraryTabsLens(
                        backdrop, barRec,
                        selected = if (tab == Tab.Library) 0 else 1,
                        onSelect = { onTab(if (it == 0) Tab.Library else Tab.Collections) },
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - shrink },
                        lift = barLift,
                    )
                }
            }
            Spacer(Modifier.width(gap1))
            // ---- Years / Months / All ----
            Box(Modifier.width(accW).height(50.dp)) {
                val a = compactP * (1f - searchP)
                if (a > .01f && accW > 40.dp) {
                    val segRec = remember { LayerRecorder() }
                    val segLift = remember { LensLift() }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = a; val s = .6f + .4f * a; scaleX = s; scaleY = s },
                    ) {
                        GlassSurface(backdrop, Modifier.fillMaxSize().swellWith(segLift, FittedGlass.SEGMENT_GROW).recordInto(segRec), RoundedCornerShape(50), lift = segLift) {}
                        ZoomSegments(zoom, onZoom, backdrop, segRec, segLift)
                    }
                }
            }
            Spacer(Modifier.width(gap2))
            // ---- search ----
            GlassSurface(backdrop, Modifier.width(searchW).height(circle), RoundedCornerShape(50), contentAlignment = Alignment.CenterStart) {
                if (searchP < .99f) {
                    val label = stringResource(R.string.search)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - searchP }
                            .pressable(role = Role.Button, onClick = onSearchOpen)
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Sym.search, null, Modifier.size(lerp(24.dp, 22.dp, shrink))) }
                }
                if (searchP > .01f) SearchField(query, onQuery, onSubmit, mode == DockMode.Search, Modifier.graphicsLayer { alpha = searchP })
            }
            // ---- ✕ (ends the search) ----
            if (closeW > .5.dp) {
                Spacer(Modifier.width(gap3))
                val closeLabel = stringResource(R.string.close)
                GlassSurface(backdrop, Modifier.width(closeW).height(50.dp).graphicsLayer { alpha = searchP }, RoundedCornerShape(50)) {
                    Box(
                        Modifier.fillMaxSize().pressable(role = Role.Button, onClick = onSearchClose).semantics { contentDescription = closeLabel },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Sym.xmarkLarge, null, Modifier.size(24.dp)) }
                }
            }
        }
    }
}

/**
 * Library | Collections with the glass lens, drawn over a bar whose glass is recorded in [glass].
 */
@Composable
fun LibraryTabsLens(
    backdrop: Backdrop?,
    glass: LayerRecorder,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    lift: LensLift? = null,
) {
    val p = LocalPalette.current
    val libLabel = stringResource(R.string.tab_library)
    val colLabel = stringResource(R.string.tab_collections)
    val measurer = rememberTextMeasurer()
    val texts = remember(libLabel, colLabel, measurer) { listOf(measurer.measure(libLabel, Type.tabLabel), measurer.measure(colLabel, Type.tabLabel)) }
    val icons = listOf(rememberVectorPainter(Sym.library), rememberVectorPainter(Sym.collections))
    val colors = lensColors(p.dark, p.blue, p.label)
    val under = remember(backdrop, glass, p.background) { lensUnder(backdrop, glass, p.background) }
    val subscribe = remember(backdrop) { lensSubscribe(backdrop) }
    // Sizes in pixels, worked out here: the item is also drawn inside the lens's layer.
    val d = androidx.compose.ui.platform.LocalDensity.current
    // Icon box and label as measured on the iPhone recording (icon ~29 × 24 dp, label ~11 dp).
    val boxW = with(d) { 29.dp.toPx() }
    val boxH = with(d) { 24.dp.toPx() }
    val gap = with(d) { 1.dp.toPx() }
    LensSelector(
        count = 2,
        selected = selected,
        onSelect = onSelect,
        config = SystemLens.config,
        colors = colors,
        labels = listOf(libLabel, colLabel),
        modifier = modifier,
        inset = 4.dp,
        under = under,
        subscribe = subscribe,
        lift = lift,
    ) { i, c, _, inLens ->
        // Icon over label, as the tabs always were: a 27 × 24 dp icon box, 1 dp gap.
        val tint = if (inLens) colors.accent else colors.glyph
        val t = texts[i]
        val total = boxH + gap + t.size.height
        val top = c.y - total / 2f
        val painter = icons[i]
        val isz = painter.intrinsicSize
        val sc = minOf(boxW / isz.width, boxH / isz.height)
        val iw = isz.width * sc
        val ih = isz.height * sc
        translate(c.x - iw / 2f, top + (boxH - ih) / 2f) {
            with(painter) { draw(androidx.compose.ui.geometry.Size(iw, ih), colorFilter = ColorFilter.tint(tint)) }
        }
        drawText(t, color = tint, topLeft = Offset(c.x - t.size.width / 2f, top + boxH + gap))
    }
}

@Composable
private fun ZoomSegments(zoom: Zoom, onZoom: (Zoom) -> Unit, backdrop: Backdrop?, glass: LayerRecorder, lift: LensLift) {
    val p = LocalPalette.current
    val order = listOf(Zoom.Years, Zoom.Months, Zoom.All)
    val labels = order.map { z ->
        stringResource(
            when (z) {
                Zoom.Years -> R.string.years
                Zoom.Months -> R.string.months
                Zoom.All -> R.string.all
            }
        )
    }
    val measurer = rememberTextMeasurer()
    // The words measure ~16.5 dp on the iPhone recording.
    val segStyle = Type.subhead.copy(fontSize = 16.5.sp, lineHeight = 21.sp)
    val medium = remember(labels, measurer) { labels.map { measurer.measure(it, segStyle.copy(fontWeight = FontWeight.Medium)) } }
    val semi = remember(labels, measurer) { labels.map { measurer.measure(it, segStyle.copy(fontWeight = FontWeight.SemiBold)) } }
    // The selected word stays the label colour (only its weight changes), as on iPhone.
    val colors = lensColors(p.dark, p.label, p.label).copy(ink = p.label)
    val under = remember(backdrop, glass, p.background) { lensUnder(backdrop, glass, p.background) }
    val subscribe = remember(backdrop) { lensSubscribe(backdrop) }
    LensSelector(
        count = 3,
        selected = order.indexOf(zoom),
        onSelect = { onZoom(order[it]) },
        config = SystemLens.config,
        colors = colors,
        labels = labels,
        modifier = Modifier.fillMaxSize(),
        inset = if (GlassStyle.before) 3.dp else 4.3.dp,
        under = under,
        subscribe = subscribe,
        lift = lift,
        heldW = FittedGlass.HELD_W_SEGMENT,
        grow = FittedGlass.SEGMENT_GROW,
    ) { i, c, _, inLens ->
        val t = if (inLens) semi[i] else medium[i]
        drawText(t, color = p.label, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onSubmit: () -> Unit, active: Boolean, modifier: Modifier) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(active) {
        if (active) {
            delay(260); runCatching { focus.requestFocus() }; keyboard?.show()
        } else keyboard?.hide()
    }
    Row(modifier.fillMaxSize().padding(start = 15.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Sym.search, null, Modifier.size(19.dp), tint = p.secondaryLabel)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(R.string.search_hint), style = Type.body, color = p.secondaryLabel, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = Type.body.copy(color = p.label),
                cursorBrush = SolidColor(p.blue),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit(); keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        // iPhone: a microphone at the end of the empty field (speak the search).
        if (query.isEmpty()) {
            val speak = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
                r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { onQuery(it); onSubmit() }
            }
            val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].toLanguageTag()
            val micLabel = stringResource(R.string.dictate)
            Box(
                Modifier.size(34.dp).pressable {
                    runCatching {
                        speak.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, lang))
                    }
                }.semantics { contentDescription = micLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(Sym.mic, null, Modifier.size(20.dp), tint = p.secondaryLabel) }
        }
        if (query.isNotEmpty()) {
            val label = stringResource(R.string.clear_search)
            Box(
                Modifier
                    .size(30.dp)
                    .pressable { onQuery("") }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(19.dp).background(p.tertiaryLabel, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Sym.xmark, null, Modifier.size(11.dp), tint = if (p.dark) Color.Black else Color.White)
                }
            }
        }
    }
}
