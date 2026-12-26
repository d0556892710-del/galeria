package com.galeria.app.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import com.galeria.app.glass.lens.LayerRecorder

/**
 * What lies under a lens selector, in the selector's coordinates: the page colour [base], the page
 * (the live backdrop) and, over it, the bar's own glass ([bar], recorded where the bar draws).
 */
fun lensUnder(b: Backdrop?, bar: LayerRecorder?, base: Color): (DrawScope.(Offset, Float) -> Unit)? {
    if (b == null) return null
    return { origin, _ ->
        // The page's own colour first: the recorded page has no background, and where it is empty
        // (the gaps between photos) the lens would turn see-through and show the label beneath.
        drawRect(base)
        b.layer?.let { src -> translate(b.origin.x - origin.x, b.origin.y - origin.y) { drawLayer(src) } }
        bar?.layer?.let { l ->
            // iPhone's bubble shows the page and the bar as they are, bar edge included. The bar may
            // have swollen under it, so it is drawn at its own place.
            if (GlassStyle.before) drawLayer(l)
            else translate(bar.origin.x - origin.x, bar.origin.y - origin.y) { drawLayer(l) }
        }
    }
}

/** Redraw the lens whenever the page behind it redraws (it moves, scrolls, loads). */
fun lensSubscribe(b: Backdrop?): ((() -> Unit) -> (() -> Unit))? =
    b?.let { bd -> { l -> bd.add(l); { bd.remove(l) } } }
