package com.galeria.app.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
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
    return { origin, lift ->
        // The page's own colour first: the recorded page has no background, and where it is empty
        // (the gaps between photos) the lens would turn see-through and show the label beneath.
        drawRect(base)
        b.layer?.let { src -> translate(b.origin.x - origin.x, b.origin.y - origin.y) { drawLayer(src) } }
        bar?.layer?.let { l ->
            // At rest the pill sits on the bar's glass. Lifted, iPhone's bubble rises out of the bar
            // and shows the photos themselves, clear and magnified, not the bar's frosted glass.
            val a = if (GlassStyle.before) 1f else (1f - lift).coerceIn(0f, 1f)
            if (a > .999f) drawLayer(l)
            else if (a > .001f) {
                val bounds = Rect(0f, 0f, l.size.width.toFloat(), l.size.height.toFloat())
                drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = a })
                drawLayer(l)
                drawContext.canvas.restore()
            }
        }
    }
}

/** Redraw the lens whenever the page behind it redraws (it moves, scrolls, loads). */
fun lensSubscribe(b: Backdrop?): ((() -> Unit) -> (() -> Unit))? =
    b?.let { bd -> { l -> bd.add(l); { bd.remove(l) } } }
