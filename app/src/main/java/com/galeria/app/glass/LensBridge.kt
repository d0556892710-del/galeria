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
fun lensUnder(b: Backdrop?, bar: LayerRecorder?, base: Color): (DrawScope.(Offset) -> Unit)? {
    if (b == null) return null
    return { origin ->
        // The page's own colour first: the recorded page has no background, and where it is empty
        // (the gaps between photos) the lens would turn see-through and show the label beneath.
        drawRect(base)
        b.layer?.let { src -> translate(b.origin.x - origin.x, b.origin.y - origin.y) { drawLayer(src) } }
        bar?.layer?.let { drawLayer(it) }
    }
}

/** Redraw the lens whenever the page behind it redraws (it moves, scrolls, loads). */
fun lensSubscribe(b: Backdrop?): ((() -> Unit) -> (() -> Unit))? =
    b?.let { bd -> { l -> bd.add(l); { bd.remove(l) } } }
