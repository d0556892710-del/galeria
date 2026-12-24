package com.galeria.lenslab

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo

/**
 * A live recording of the page behind the glass (the same mechanism as in Photos): the page
 * records itself into a GraphicsLayer (a RenderNode) every time it draws, and the glass draws
 * that RenderNode again under its own effects. A RenderNode is drawn by reference, so a page
 * that scrolls or animates shows through the glass in the same frame, with no copy and no
 * screenshot. It sees only this app's own drawing (a SurfaceView video or another app is not
 * in it).
 */
@Stable
class Backdrop {
    internal var layer: GraphicsLayer? = null
    private val listeners = ArrayList<() -> Unit>()
    internal fun add(l: () -> Unit) { listeners += l }
    internal fun remove(l: () -> Unit) { listeners -= l }
    internal fun changed() { for (i in listeners.indices.reversed()) listeners.getOrNull(i)?.invoke() }
}

/** The page must be full-screen at the window's top-left: its layer is in screen pixels. */
fun Modifier.backdropSource(b: Backdrop): Modifier = this.graphicsLayer().then(SourceElement(b))

private data class SourceElement(val b: Backdrop) : ModifierNodeElement<SourceNode>() {
    override fun create() = SourceNode(b)
    override fun update(node: SourceNode) { node.b = b }
    override fun InspectorInfo.inspectableProperties() { name = "backdropSource" }
}

private class SourceNode(var b: Backdrop) : Modifier.Node(), DrawModifierNode {
    private var layer: GraphicsLayer? = null

    override fun onAttach() {
        layer = requireGraphicsContext().createGraphicsLayer().also { b.layer = it }
    }

    override fun onDetach() {
        layer?.let {
            if (b.layer === it) b.layer = null
            requireGraphicsContext().releaseGraphicsLayer(it)
        }
        layer = null
    }

    override fun ContentDrawScope.draw() {
        val l = layer ?: return drawContent()
        l.record { this@draw.drawContent() }
        drawLayer(l)
        b.changed()
    }
}
