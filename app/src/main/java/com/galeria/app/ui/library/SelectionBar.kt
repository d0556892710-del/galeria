package com.galeria.app.ui.library

import androidx.compose.foundation.layout.Box
import com.galeria.app.ui.components.pressable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.galeria.app.R
import com.galeria.app.data.Media
import com.galeria.app.glass.Backdrop
import com.galeria.app.ui.components.GlassIconButton
import com.galeria.app.ui.components.GlassTextButton
import com.galeria.app.ui.components.Sym
import com.galeria.app.ui.components.onRootRect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.galeria.app.ui.components.plural
import com.galeria.app.ui.theme.LocalPalette
import com.galeria.app.ui.theme.Type

@Composable
fun selectionLabel(chosen: List<Media>): String {
    if (chosen.isEmpty()) return stringResource(R.string.select_items)
    val v = chosen.count { it.isVideo }
    return when {
        v == 0 -> plural(R.plurals.photos_selected, chosen.size)
        v == chosen.size -> plural(R.plurals.videos_selected, v)
        else -> plural(R.plurals.items_selected, chosen.size)
    }
}

/** Bottom bar while selecting: Share · "3 Photos Selected" · Delete. */
@Composable
fun SelectionBar(
    backdrop: Backdrop?,
    chosen: List<Media>,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    extraLabel: String? = null,
    onExtra: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** The iPhone "…" with Add to Album, Favourite, Date & Time, Location… */
    onMore: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    /** iPhone: the middle capsule ("Show Selected Photos (19)") opens the chosen items. */
    onShow: (() -> Unit)? = null,
) {
    var moreRect by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            // Same place and sizes as the compact bottom bar (measured on the iPhone): 50 dp circles,
            // 29.5 dp from the sides, centred on the bar's line.
            .padding(start = 29.5.dp, end = 29.5.dp, bottom = com.galeria.app.ui.root.dockBottomGap() + 7.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(backdrop, Sym.share, stringResource(R.string.share), onShare, size = 50.dp, iconSize = 24.dp, enabled = chosen.isNotEmpty())
        // iPhone: a glass capsule across the middle — "Select Items", then "Show Selected Photos (19)".
        Box(Modifier.weight(1f).padding(horizontal = 14.8.dp), contentAlignment = Alignment.Center) {
            val label = if (chosen.isEmpty() || onShow == null) selectionLabel(chosen) else stringResource(
                when { chosen.all { !it.isVideo } -> R.string.show_selected_photos; chosen.all { it.isVideo } -> R.string.show_selected_videos; else -> R.string.show_selected_items },
                chosen.size,
            )
            com.galeria.app.ui.components.GlassSurface(
                backdrop,
                Modifier.fillMaxWidth().height(50.dp).then(if (onShow != null && chosen.isNotEmpty()) Modifier.pressable(onClick = onShow) else Modifier),
                androidx.compose.foundation.shape.RoundedCornerShape(25.dp),
            ) {
                Text(
                    label, style = Type.body, color = p.label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
        }
        if (onMore != null) {
            GlassIconButton(
                backdrop, Sym.ellipsis, stringResource(R.string.more), { if (chosen.isNotEmpty()) onMore(moreRect) },
                Modifier.onRootRect { moreRect = it },
                size = 50.dp, iconSize = 23.dp, enabled = chosen.isNotEmpty(),
            )
            Spacer(Modifier.width(10.dp))
        } else if (extraLabel != null && onExtra != null) {
            GlassTextButton(backdrop, extraLabel, { if (chosen.isNotEmpty()) onExtra() })
            Spacer(Modifier.width(10.dp))
        }
        GlassIconButton(backdrop, Sym.trash, stringResource(R.string.delete), onDelete, size = 50.dp, iconSize = 24.dp, enabled = chosen.isNotEmpty())
    }
}
