package com.galeria.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.galeria.app.R
import com.galeria.app.data.Media
import com.galeria.app.glass.Backdrop
import com.galeria.app.glass.SystemLens
import com.galeria.app.glass.backdropSource
import com.galeria.app.glass.lens.LayerRecorder
import com.galeria.app.glass.lens.LensPagePalette
import com.galeria.app.glass.lens.LensSettingsContent
import com.galeria.app.glass.lens.recordInto
import com.galeria.app.glass.rememberBackdrop
import com.galeria.app.ui.components.GlassIconButton
import com.galeria.app.ui.components.GlassSurface
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.ThumbImage
import com.galeria.app.ui.library.LibraryTabsLens
import com.galeria.app.ui.root.AppViewModel
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type

/**
 * Settings › Glass & Lens: every value of the lens and of the glass on all surfaces, in Hebrew or
 * English, each with an ⓘ that explains it. A live tab bar over your own photos stays at the top,
 * so every change can be tried at once (hold, drag, tap).
 */
@Composable
fun GlassSettingsScreen(vm: AppViewModel, backdrop: Backdrop, onBack: () -> Unit) {
    val p = LocalPalette.current
    BackHandler(onBack = onBack)
    val hebrew = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lib by vm.visible.collectAsState()
    val pal = LensPagePalette(
        dark = p.dark, cell = p.cell, label = p.label, secondary = p.secondaryLabel, accent = p.blue,
        separator = p.separator, track = p.fill, switchOn = p.green, switchOff = p.fillStrong,
        body = Type.body, header = Type.subheadSemibold, footnote = Type.footnote,
    )
    Box(Modifier.fillMaxSize().background(p.groupedBackground)) {
        Column(
            Modifier
                .fillMaxSize()
                .backdropSource(backdrop)
                .background(p.groupedBackground)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 60.dp),
        ) {
            Text(stringResource(R.string.glass_lens), style = Type.largeTitle, color = p.label, modifier = Modifier.padding(start = 20.dp, bottom = 12.dp))
            GlassPreview(lib.take(12))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 40.dp),
            ) {
                LensSettingsContent(SystemLens.config, pal, hebrew) { vm.saveLens() }
            }
        }
        Box(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 8.dp)) {
            GlassIconButton(backdrop, Sym.chevronBack, stringResource(R.string.back), onBack)
        }
    }
}

/** Your newest photos behind the real tab bar and search button, as in the Library. */
@Composable
private fun GlassPreview(photos: List<Media>) {
    val p = LocalPalette.current
    val pb = rememberBackdrop()
    var tab by remember { mutableIntStateOf(0) }
    val px = with(LocalDensity.current) { 110.dp.roundToPx() }
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(184.dp)
            .clip(RoundedCornerShape(26.dp))
    ) {
        Column(Modifier.fillMaxSize().backdropSource(pb).background(p.background), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (photos.isEmpty()) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3A7BD5), Color(0xFFF7B267), Color(0xFFE85D75)))))
            } else {
                for (r in 0 until 2) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (c in 0 until 4) {
                            val m = photos.getOrNull((r * 4 + c) % photos.size)
                            Box(Modifier.weight(1f).fillMaxHeight()) { if (m != null) ThumbImage(m, px, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            val rec = remember { LayerRecorder() }
            Box(Modifier.size(width = 182.dp, height = 58.dp)) {
                GlassSurface(pb, Modifier.fillMaxSize().recordInto(rec), RoundedCornerShape(50)) {}
                LibraryTabsLens(pb, rec, tab, { tab = it }, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(10.dp))
            GlassSurface(pb, Modifier.size(58.dp), CircleShape) { Icon(Sym.search, null, Modifier.size(23.dp)) }
        }
    }
}
