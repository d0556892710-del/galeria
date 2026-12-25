package com.galeria.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.galeria.app.R
import com.galeria.app.data.Flags
import com.galeria.app.data.PhotoFill
import com.galeria.app.data.ThemeMode
import com.galeria.app.glass.Backdrop
import com.galeria.app.ui.components.LocalOverlays
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.countLine
import com.galeria.app.ui.components.pressable
import com.galeria.app.ui.root.AppViewModel
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type
import com.galeria.app.ui.viewer.Keywords
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The iPhone's profile sheet (Collections › profile picture): the library count and the Photos
 * options iPhone keeps there — View Options, Sharing, Keywords, Ratings, Featured. Pull it down or
 * tap ✕ to close. The app's own settings (glass, language, theme…) are outside the gallery, like
 * iPhone's Settings app: long-press the Photos icon › Settings.
 */
@Composable
fun ProfileSheet(vm: AppViewModel, backdrop: Backdrop, onClose: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val s by vm.settings.collectAsState()
    val lib by vm.library.collectAsState()
    val sheetBg = if (p.dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val group = if (p.dark) Color(0xFF2C2C2E) else Color.White
    val closeLabel = stringResource(R.string.close)

    // Slides up from the bottom; follows the finger down and closes past a point.
    var drop by remember { mutableFloatStateOf(2400f) }
    var anim by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun animDrop(to: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>, after: () -> Unit = {}) {
        anim?.cancel()
        anim = scope.launch { androidx.compose.animation.core.animate(drop, to, animationSpec = spec) { v, _ -> drop = v }; after() }
    }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animDrop(0f, spring(dampingRatio = .9f, stiffness = 320f)) }
    fun close() {
        if (closing) return
        closing = true
        animDrop(2600f, tween(260)) { onClose() }
    }
    BackHandler { close() }
    var page by remember { mutableIntStateOf(0) } // 0 = options, 1 = keywords
    val scroll = rememberScrollState()
    val pull = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && drop > 0f) {
                    val take = maxOf(available.y, -drop)
                    anim?.cancel(); drop += take
                    return Offset(0f, take)
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    anim?.cancel(); drop += available.y
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drop <= 0f) return Velocity.Zero
                if (drop > with(density) { 140.dp.toPx() } || available.y > 1800f) close()
                else animDrop(0f, spring(dampingRatio = .85f, stiffness = 420f))
                return available
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Dim behind the sheet.
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = (1f - drop / 1600f).coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = .45f))
                .pressable(role = Role.Button) { close() }
        )
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 10.dp)
                .offset { IntOffset(0, drop.roundToInt()) }
                .clip(RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp))
                .background(sheetBg)
                .clickable(remember { MutableInteractionSource() }, indication = null) {} // taps inside don't reach the dim
        ) {
            Box(Modifier.fillMaxSize()) {
                if (page == 0) Column(
                    Modifier.fillMaxSize().nestedScroll(pull).verticalScroll(scroll)
                        .windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 36.dp),
                ) {
                    Spacer(Modifier.height(56.dp))
                    // The picture: a plain person, as for an account without a photo.
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).size(96.dp).background(if (p.dark) Color.White else Color(0xFFC7C7CC), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Sym.person, null, Modifier.size(58.dp), tint = if (p.dark) Color.Black else Color.White) }
                    Text(
                        countLine(lib.count { !it.isVideo }, lib.count { it.isVideo }),
                        style = Type.subheadSemibold, color = p.label, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
                    )

                    // Appearance, as in iPhone's Settings › Display: Light / Dark and Automatic.
                    Head(stringResource(R.string.appearance))
                    Group(group) { AppearancePicker(s.theme) { vm.setTheme(it) } }

                    Head(stringResource(R.string.view_options))
                    Group(group) {
                        Switch(stringResource(R.string.auto_play_motion), s.autoPlay) { vm.setFlag(Flags.AutoPlay, it) }
                        Sep()
                        Switch(stringResource(R.string.loop_videos), s.loopVideos) { vm.setFlag(Flags.Loop, it) }
                    }
                    Gap()
                    Group(group) { Switch(stringResource(R.string.full_hdr), s.fullHdr) { vm.setFlag(Flags.Hdr, it) } }
                    Foot(stringResource(R.string.full_hdr_footer))
                    Gap()
                    Group(group) {
                        Switch(stringResource(R.string.zoom_to_fill), s.photoFill != PhotoFill.Off) {
                            vm.setPhotoFill(if (it) PhotoFill.Smart else PhotoFill.Off)
                        }
                    }
                    Foot(stringResource(R.string.zoom_fill_footer))

                    Head(stringResource(R.string.sharing))
                    Group(group) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 20.dp).graphicsLayer { alpha = .35f },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.shared_library), style = Type.body, color = p.label, modifier = Modifier.weight(1f))
                            Text(stringResource(R.string.set_up), style = Type.body, color = p.secondaryLabel)
                            Icon(Sym.chevronForward, null, Modifier.padding(start = 8.dp).size(13.dp), tint = p.tertiaryLabel)
                        }
                    }
                    Foot(stringResource(R.string.shared_library_footer))
                    Gap(); Gap()
                    Group(group) { Nav(stringResource(R.string.manage_keywords)) { page = 1 } }
                    Gap(); Gap()
                    Group(group) { Switch(stringResource(R.string.show_ratings), s.ratings) { vm.setFlag(Flags.Ratings, it) } }

                    Head(stringResource(R.string.featured_header))
                    Group(group) { Switch(stringResource(R.string.show_featured), s.featured) { vm.setFlag(Flags.Featured, it) } }
                    Foot(stringResource(R.string.show_featured_footer))
                    Gap()
                    Group(group) { Switch(stringResource(R.string.show_holidays), s.holidays) { vm.setFlag(Flags.Holidays, it) } }
                    Foot(stringResource(R.string.show_holidays_footer))
                    Gap()
                    Group(group) {
                        val done = stringResource(R.string.memories_reset)
                        Text(
                            stringResource(R.string.reset_memories), style = Type.body, color = p.blue,
                            modifier = Modifier.fillMaxWidth().pressable { overlays.toast(done) }.padding(horizontal = 20.dp, vertical = 15.dp),
                        )
                    }
                    Foot(stringResource(R.string.reset_memories_footer))
                } else KeywordsPage(group, onBack = { page = 0 })

                // ✕ (top corner, like iPhone's sheets)
                Box(
                    Modifier.align(Alignment.TopEnd).padding(14.dp).size(44.dp)
                        .background(if (p.dark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA), CircleShape)
                        .pressable { close() }
                        .semantics { contentDescription = closeLabel },
                    contentAlignment = Alignment.Center,
                ) { Icon(Sym.xmark, null, Modifier.size(17.dp), tint = p.label) }
            }
        }
    }
}

/** Manage Keywords: every keyword with how many photos have it; Remove takes it off all of them. */
@Composable
private fun KeywordsPage(group: Color, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val all = remember(version) { Keywords.all(ctx) }
    val counts = remember(all) {
        all.values.flatten().groupingBy { it }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 36.dp)) {
        Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Sym.chevronBack, stringResource(R.string.back),
                Modifier.size(44.dp).clip(CircleShape).pressable(onClick = onBack).padding(12.dp), tint = p.label,
            )
            Text(stringResource(R.string.keywords), style = Type.headline, color = p.label, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Spacer(Modifier.size(44.dp))
        }
        if (counts.isEmpty()) {
            Text(stringResource(R.string.no_keywords), style = Type.title3, color = p.label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 120.dp))
            Text(stringResource(R.string.no_keywords_sub), style = Type.subhead, color = p.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 40.dp, end = 40.dp))
        } else Group(group) {
            counts.forEachIndexed { i, (k, n) ->
                if (i > 0) Sep()
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("#$k", style = Type.body, color = p.label, modifier = Modifier.weight(1f))
                    Text("$n", style = Type.body, color = p.secondaryLabel, modifier = Modifier.padding(end = 16.dp))
                    Text(
                        stringResource(R.string.remove), style = Type.body, color = p.red,
                        modifier = Modifier.pressable {
                            all.forEach { (id, list) -> if (k in list) Keywords.set(ctx, id, list - k) }
                            version++
                        },
                    )
                }
            }
        }
    }
}

/** Two little phones (Light, Dark) with a round check under the one in use, then the Automatic switch. */
@Composable
private fun AppearancePicker(mode: ThemeMode, onChange: (ThemeMode) -> Unit) {
    val p = LocalPalette.current
    val sysDark = isSystemInDarkTheme()
    val auto = mode == ThemeMode.System
    val darkNow = if (auto) sysDark else mode == ThemeMode.Dark
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(false, true).forEach { dark ->
            val label = stringResource(if (dark) R.string.theme_dark else R.string.theme_light)
            val on = darkNow == dark
            Column(
                Modifier.pressable(role = Role.RadioButton) { onChange(if (dark) ThemeMode.Dark else ThemeMode.Light) }
                    .semantics { contentDescription = label; selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PhonePreview(dark)
                Text(label, style = Type.subhead, color = p.label, modifier = Modifier.padding(top = 10.dp))
                Box(
                    Modifier.padding(top = 8.dp).size(24.dp)
                        .then(if (on) Modifier.background(p.blue, CircleShape) else Modifier.border(1.5.dp, p.tertiaryLabel, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(Sym.checkmark, null, Modifier.size(13.dp), tint = Color.White) }
            }
        }
    }
    Sep()
    Switch(stringResource(R.string.theme_system), auto) { turnOn ->
        // Turning Automatic off keeps the look the phone has right now.
        onChange(if (turnOn) ThemeMode.System else if (sysDark) ThemeMode.Dark else ThemeMode.Light)
    }
}

/** A tiny Photos screen: a grid of photos and the tab bar, in light or dark. */
@Composable
private fun PhonePreview(dark: Boolean) {
    val bg = if (dark) Color.Black else Color.White
    val tile = if (dark) listOf(Color(0xFF3A3A3C), Color(0xFF48484A), Color(0xFF2C2C2E)) else listOf(Color(0xFFD1D1D6), Color(0xFFE5E5EA), Color(0xFFC7C7CC))
    val bar = if (dark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    Box(
        Modifier.size(74.dp, 152.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .border(1.dp, if (dark) Color(0xFF48484A) else Color(0xFFC7C7CC), RoundedCornerShape(14.dp))
    ) {
        Column(Modifier.fillMaxSize().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.padding(start = 6.dp, bottom = 4.dp).size(30.dp, 6.dp).background(if (dark) Color.White else Color.Black, RoundedCornerShape(3.dp)))
            repeat(5) { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) { c -> Box(Modifier.weight(1f).height(22.dp).background(tile[(r + c) % 3])) }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).size(46.dp, 12.dp).background(bar, RoundedCornerShape(6.dp)))
    }
}

@Composable private fun Head(text: String) {
    Text(text, style = Type.subheadSemibold, color = LocalPalette.current.secondaryLabel, modifier = Modifier.padding(start = 36.dp, end = 36.dp, top = 22.dp, bottom = 8.dp))
}
@Composable private fun Foot(text: String) {
    Text(text, style = Type.footnote, color = LocalPalette.current.secondaryLabel, modifier = Modifier.padding(start = 36.dp, end = 36.dp, top = 8.dp))
}
@Composable private fun Gap() = Spacer(Modifier.height(14.dp))
@Composable private fun Group(color: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(color), verticalArrangement = Arrangement.Top, content = content)
}
@Composable private fun Sep() {
    Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(LocalPalette.current.separator))
}
@Composable private fun Switch(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).pressable(role = Role.Switch) { onChange(!on) }.padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Type.body, color = p.label, modifier = Modifier.weight(1f))
        IosSwitch(on)
    }
}
@Composable private fun Nav(title: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).pressable(onClick = onClick).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Type.body, color = p.label, modifier = Modifier.weight(1f))
        Icon(Sym.chevronForward, null, Modifier.size(13.dp), tint = p.tertiaryLabel)
    }
}
