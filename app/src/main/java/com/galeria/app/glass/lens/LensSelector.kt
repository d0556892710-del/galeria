package com.galeria.app.glass.lens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.galeria.app.glass.FittedGlass
import com.galeria.app.glass.LensLift
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Colours of a lens selector. [pill] is the resting selection (darker than the bar on iPhone). */
data class LensColors(
    val glyph: Color,
    val accent: Color,
    val pill: Color,
    val shadowScale: Float = 1f,
    /** The resting selection when it is clear glass ([LensConfig.restClear]): a faint sheen. */
    val pillClear: Color = Color.White.copy(alpha = .06f),
    /** With the glass shader, the dark pill keeps [pillAmp] × brightness^[pillPow] of the glass under
     *  it (0 = a fixed [pill] tint, which is also the fallback without the shader). */
    val pillAmp: Float = 0f,
    val pillPow: Float = 0f,
    /** With the fitted glass: the selected item in one colour, or null = iPhone's vibrant blue. */
    val ink: Color? = null,
    /** With the fitted glass: a plain resting tint instead of iPhone's dark-mode selection. */
    val flat: Color? = null,
)

/** iPhone's values, measured from iOS 26 Photos screenshots. */
fun lensColors(dark: Boolean, accent: Color, glyph: Color): LensColors =
    // Version 4.12 (a setting, to compare with): a near-opaque dark pill, though by default the
    // resting pill was clear glass then.
    if (dark && com.galeria.app.glass.GlassStyle.before) LensColors(glyph, accent, Color(0xFF1C1C1E).copy(alpha = .96f), 1f, Color.White.copy(alpha = .06f))
    // Measured on the iPhone (dark): the resting pill darkens the bar's glass by ~46% where the bar
    // reads 57 (over a dark card) and by ~27% where it reads ~135 (over photos, fitted against the
    // photos once scrolled out from under the bar): it keeps .89 × brightness^(1/3) of it.
    else if (dark) LensColors(glyph, accent, Color.Black.copy(alpha = .365f), 1f, Color.White.copy(alpha = .06f), pillAmp = .89f, pillPow = 1f / 3f)
    else LensColors(glyph, accent, Color.Black.copy(alpha = .075f), .6f, Color.Black.copy(alpha = .035f), ink = accent, flat = Color.Black.copy(alpha = .075f))

/**
 * How much of the lens optics the resting pill keeps: clear glass shows its rim, a little bending
 * and its highlights even when untouched; the dark pill shows none.
 */
internal fun restOptics(cfg: LensConfig): Float = if (restClear(cfg)) .45f else 0f

/** Clear resting glass: the setting, or always with the glass of version 4.12 (its default then). */
internal fun restClear(cfg: LensConfig): Boolean = com.galeria.app.glass.GlassStyle.before || cfg.restClear

/**
 * Records what an element draws (a bar's glass, say) into a layer, so a lens above it can show
 * it under the glass.
 */
class LayerRecorder {
    var layer: GraphicsLayer? = null
        internal set
    /** Where it was drawn, in the window. */
    var origin: Offset = Offset.Zero
        internal set
}

fun Modifier.recordInto(r: LayerRecorder): Modifier = this.then(RecordElement(r))

private data class RecordElement(val r: LayerRecorder) : ModifierNodeElement<RecordNode>() {
    override fun create() = RecordNode(r)
    override fun update(node: RecordNode) { node.r = r; node.r.layer = node.layer }
    override fun InspectorInfo.inspectableProperties() { name = "recordInto" }
}

private class RecordNode(var r: LayerRecorder) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    var layer: GraphicsLayer? = null
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) { r.origin = coordinates.positionInRoot() }
    override fun onAttach() {
        layer = requireGraphicsContext().createGraphicsLayer().also { r.layer = it }
    }
    override fun onDetach() {
        layer?.let {
            if (r.layer === it) r.layer = null
            requireGraphicsContext().releaseGraphicsLayer(it)
        }
        layer = null
    }
    override fun ContentDrawScope.draw() {
        val l = layer ?: return drawContent()
        l.record { this@draw.drawContent() }
        drawLayer(l)
    }
}

/**
 * A row of [count] equal items (tabs, segments) whose selection is the iOS 26 glass lens: a flat
 * pill at rest; touched, it lifts into a magnifying lens that follows the finger, bends and splits
 * light at its rim, stretches while it moves and lands with a wobble.
 *
 * The selector draws the items itself, through [drawItem] (once for everything outside the lens,
 * once in the selection colour for what is under it). [under] draws whatever lies beneath the
 * selector (the page and the bar's glass), in the selector's own coordinates; [origin] is the
 * selector's position in the window. [subscribe] lets the selector redraw when that changes.
 */
@Composable
fun LensSelector(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    config: LensConfig,
    colors: LensColors,
    labels: List<String>,
    modifier: Modifier = Modifier,
    inset: Dp = 4.dp,
    under: (DrawScope.(origin: Offset, lift: Float) -> Unit)? = null,
    subscribe: ((() -> Unit) -> (() -> Unit))? = null,
    /** Keep the lens lifted without a finger (to show the bubble while its values change). */
    holdLifted: Boolean = false,
    /** Told how far the bubble is lifted, so the bar under it can swell with it. */
    lift: LensLift? = null,
    /** The held bubble's width in items, and how much the bar and its items swell (fitted glass). */
    heldW: Float = FittedGlass.HELD_W,
    grow: Float = FittedGlass.BAR_GROW,
    drawItem: DrawScope.(index: Int, center: Offset, itemSize: Size, inLens: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    val motion = remember(config) { LensMotion(config) }
    val select by rememberUpdatedState(onSelect)
    val insetPx = with(density) { inset.toPx() }

    SideEffect {
        motion.holdLift = holdLifted
        if (!motion.pressed && motion.selected != selected) motion.select(selected)
    }
    DisposableEffect(motion, view) {
        motion.onCross = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        motion.onRelease = { select(it) }
        onDispose { motion.onCross = null; motion.onRelease = null }
    }
    // Runs only while something moves; at rest it waits for a touch.
    LaunchedEffect(motion) {
        var last = 0L
        while (true) {
            if (motion.atRest()) {
                last = 0L
                motion.wake.receive()
            }
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 120f else ((now - last) / 1e9f).coerceIn(0f, .05f)
                last = now
                motion.step(dt)
                if (lift != null && lift.value != motion.lift) lift.value = motion.lift
            }
        }
    }

    Box(
        modifier
            .onSizeChanged { s ->
                val w = s.width.toFloat()
                val itemW = (w - 2f * insetPx) / count
                val c = FloatArray(count) { i -> if (rtl) w - insetPx - itemW * (i + .5f) else insetPx + itemW * (i + .5f) }
                motion.layout(c, itemW, density.density)
            }
            .graphicsLayer()
            .then(LensElement(motion, config, colors, count, insetPx, rtl, under, subscribe, heldW, grow, drawItem))
            .pointerInput(motion) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    motion.press(down.position.x)
                    down.consume()
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            motion.drag(ch.position.x)
                            ch.consume()
                        }
                    } finally {
                        motion.release()
                    }
                }
            }
    ) {
        // For TalkBack and UI tests: one invisible node per item, in reading order.
        Row(Modifier.fillMaxSize()) {
            for (i in 0 until count) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            role = Role.Tab
                            this.selected = i == selected
                            contentDescription = labels.getOrElse(i) { "" }
                            onClick { select(i); true }
                        }
                )
            }
        }
    }
}

private data class LensElement(
    val motion: LensMotion,
    val config: LensConfig,
    val colors: LensColors,
    val count: Int,
    val inset: Float,
    val rtl: Boolean,
    val under: (DrawScope.(Offset, Float) -> Unit)?,
    val subscribe: ((() -> Unit) -> (() -> Unit))?,
    val heldW: Float,
    val grow: Float,
    val drawItem: DrawScope.(Int, Offset, Size, Boolean) -> Unit,
) : ModifierNodeElement<LensNode>() {
    override fun create() = LensNode(this)
    override fun update(node: LensNode) = node.update(this)
    override fun InspectorInfo.inspectableProperties() { name = "lensSelector" }
}

private class LensNode(var e: LensElement) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var glassL: GraphicsLayer? = null
    private var glyphL: GraphicsLayer? = null
    private var glassSh: Any? = null
    private var glyphSh: Any? = null
    private var fitSh: Any? = null
    private var origin = Offset.Zero
    private var unsubscribe: (() -> Unit)? = null
    private val p = LensParams()
    private val listener: () -> Unit = { if (isAttached) invalidateDraw() }

    fun update(n: LensElement) {
        if (n.subscribe !== e.subscribe && isAttached) {
            unsubscribe?.invoke(); unsubscribe = n.subscribe?.invoke(listener)
        }
        e = n
        invalidateDraw()
    }

    override fun onAttach() {
        val g = requireGraphicsContext()
        glassL = g.createGraphicsLayer().also { it.clip = true }
        glyphL = g.createGraphicsLayer().also { it.clip = true }
        glassSh = LensFx.newShader()
        glyphSh = LensFx.newShader()
        fitSh = FittedGlass.newLens()
        unsubscribe = e.subscribe?.invoke(listener)
    }

    override fun onDetach() {
        unsubscribe?.invoke(); unsubscribe = null
        val g = requireGraphicsContext()
        glassL?.let { g.releaseGraphicsLayer(it) }
        glyphL?.let { g.releaseGraphicsLayer(it) }
        glassL = null; glyphL = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val o = coordinates.positionInRoot()
        if (o != origin) {
            origin = o; invalidateDraw()
        }
    }

    private fun center(i: Int, w: Float): Float {
        val itemW = (w - 2f * e.inset) / e.count
        return if (e.rtl) w - e.inset - itemW * (i + .5f) else e.inset + itemW * (i + .5f)
    }

    /** The items, in the selector's coordinates (also when drawn into a lens layer). */
    private fun DrawScope.items(inLens: Boolean, w: Float, h: Float) {
        val itemSize = Size((w - 2f * e.inset) / e.count, h - 2f * e.inset)
        for (i in 0 until e.count) e.drawItem(this, i, Offset(center(i, w), h / 2f), itemSize, inLens)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    /** The items around the bar's centre, [grow] times their distance from it and [zoom] times their size. */
    private fun DrawScope.itemsScaled(inLens: Boolean, w: Float, h: Float, grow: Float, zoom: Float) {
        val itemSize = Size((w - 2f * e.inset) / e.count, h - 2f * e.inset)
        for (i in 0 until e.count) {
            val c = Offset(w / 2f + (center(i, w) - w / 2f) * grow, h / 2f)
            scale(zoom, zoom, c) { e.drawItem(this, i, c, itemSize, inLens) }
        }
    }

    /** iPhone's bubble (see [FittedGlass]): one pass over a layer holding the page above and the items below. */
    @androidx.annotation.RequiresApi(33)
    private fun ContentDrawScope.fitted(sh: Any, layer: GraphicsLayer, under: DrawScope.(Offset, Float) -> Unit) {
        val m = e.motion
        val w = size.width
        val h = size.height
        val itemW = (w - 2f * e.inset) / e.count
        val lift = m.lift.coerceIn(-.2f, 1.25f)
        val lift01 = lift.coerceIn(0f, 1f)
        val g = 1f + (e.grow - 1f) * lift
        itemsScaled(false, w, h, g, g)

        // At rest one item, inset in the bar; held, larger than the bar and flatter while it moves.
        val hw = lerp(itemW, itemW * e.heldW, lift) / 2f
        val hh = lerp(h - 2f * e.inset, h * FittedGlass.HELD_H, lift) / 2f * (1f + m.squash * lift01)
        val cx = w / 2f + (m.x - w / 2f) * lerp(1f, e.grow, lift01)
        val cy = h / 2f
        val margin = 18f * density
        val left = floor(cx - hw - margin)
        val top = floor(cy - hh - margin)
        val lw = ceil(2f * (hw + margin)).toInt() + 1
        val lh = ceil(2f * (hh + margin)).toInt() + 1
        fun rgba(c: Color) = floatArrayOf(c.red, c.green, c.blue, c.alpha)
        layer.renderEffect = FittedGlass.lens(
            sh, lw.toFloat(), lh.toFloat(), cx - left, cy - top, hw, hh, density, lift01,
            e.colors.ink?.let(::rgba), e.colors.flat?.let(::rgba),
        ).asComposeRenderEffect()
        val dens = Density(density, fontScale)
        layer.record(dens, layoutDirection, IntSize(lw, lh * 2)) {
            clipRect(0f, 0f, lw.toFloat(), lh.toFloat()) {
                translate(-left, -top) { under(this, origin, lift01) }
            }
            clipRect(0f, lh.toFloat(), lw.toFloat(), lh * 2f) {
                translate(-left, lh - top) { itemsScaled(true, w, h, g, lerp(1f, e.grow * FittedGlass.GLYPH, lift)) }
            }
        }
        translate(left, top) { drawLayer(layer) }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (size.width < 1f || size.height < 1f) return
        val m = e.motion
        val cfg = e.config
        val col = e.colors
        val dp = density
        val w = size.width
        val h = size.height
        val itemW = (w - 2f * e.inset) / e.count
        val fit = fitSh
        val gl = glassL
        val un = e.under
        if (!com.galeria.app.glass.GlassStyle.before && Build.VERSION.SDK_INT >= 33 && fit != null && gl != null && un != null) {
            fitted(fit, gl, un)
            return
        }

        // Everything outside the lens, in the normal colour.
        items(false, w, h)

        val lift = m.lift.coerceIn(-.2f, 1.25f)
        val lift01 = lift.coerceIn(0f, 1f)
        val st = m.stretch
        val s = abs(st)
        // Resting pill: one item, inset inside the bar. Lifted (measured on iPhone): 1.17 × item,
        // 1.14 × bar, a capsule with fuller ends. Moving: a little longer, flatter, rounder.
        val lw0 = lerp(itemW, itemW * cfg.liftW.value, lift) * (1f + .55f * s)
        val lh0 = lerp(h - 2f * e.inset, h * cfg.liftH.value, lift) * (1f - .30f * s)
        val cx = m.x
        val cy = h / 2f
        val ry = lh0 / 2f
        val rx = lerp(lh0 / 2f, lw0 / 2f, (cfg.round.value * lift01 + .9f * s).coerceIn(0f, 1f)).coerceAtMost(lw0 / 2f)

        val gL = glassL
        val yL = glyphL
        val gs = glassSh
        val ys = glyphSh
        val under = e.under
        if (Build.VERSION.SDK_INT < 33 || gs == null || ys == null || gL == null || yL == null || under == null) {
            // No AGSL (or nothing to bend): a pill that grows, without bending what is under it.
            val path = Path().apply { addRoundRect(RoundRect(cx - lw0 / 2f, cy - lh0 / 2f, cx + lw0 / 2f, cy + lh0 / 2f, CornerRadius(rx, ry))) }
            val pill = if (restClear(cfg)) col.pillClear else col.pill
            clipPath(path) {
                drawRect(pill.copy(alpha = pill.alpha * (1f - lift01)))
                drawRect(Color.White.copy(alpha = .08f * lift01))
                items(true, w, h)
            }
            drawPath(path, Color.White.copy(alpha = .25f * lift01), style = Stroke(1.2f * dp))
            return
        }

        val margin = max(cfg.refraction.value * dp * 1.6f, 16f * dp) + 12f * dp
        val left = floor(cx - lw0 / 2f - margin)
        val top = floor(cy - lh0 / 2f - margin)
        val lw = ceil(lw0 + 2f * margin).toInt() + 1
        val lh = ceil(lh0 + 2f * margin).toInt() + 1

        // The light turns as the lens travels along the bar and tips with its speed.
        val angle = -.785f + (cx - w / 2f) / w * 1.4f + st * 1.2f

        p.width = lw.toFloat(); p.height = lh.toFloat()
        p.cx = cx - left; p.cy = cy - top
        p.hw = lw0 / 2f; p.hh = lh0 / 2f
        p.rx = rx; p.ry = ry
        // Clear resting glass keeps part of the optics (rim, a little bending, highlights).
        val rest = restOptics(cfg)
        val optics = max(lift01, rest)
        val clear = restClear(cfg)
        val pill = if (clear) col.pillClear else col.pill
        p.zoom = 1f + (cfg.zoom.value - 1f) * lift01
        p.refr = cfg.refraction.value * dp * max(lift01, rest * .7f)
        p.band = min(lw0, lh0) / 2f * cfg.band.value
        p.disp = cfg.dispersion.value * max(lift01, rest * .5f) * (1f + .5f * s)
        p.lx = cos(angle); p.ly = sin(angle)
        p.spec = cfg.highlight.value
        p.dp = dp
        p.tr = pill.red; p.tg = pill.green; p.tb = pill.blue
        val curved = !clear && col.pillAmp > 0f
        p.ta = (if (curved) 1f else pill.alpha) * (1f - lift01)
        p.pillAmp = if (curved) col.pillAmp else 0f; p.pillPow = col.pillPow
        p.lift = optics
        p.shadow = cfg.shadow.value * lift01 * col.shadowScale
        p.hlBg = 0f

        // Recorded with a plain Density: reading the density inside a record started from a node's
        // draw scope loops forever in Compose 1.7 (StackOverflowError), and [drawItem] may read it.
        val dens = Density(density, fontScale)
        // Pass 1: the glass, over everything under it.
        gL.renderEffect = LensFx.effect(gs, p, glyphs = false).asComposeRenderEffect()
        gL.record(dens, layoutDirection, IntSize(lw, lh)) {
            translate(-left, -top) { under(this, origin, lift01) }
        }
        translate(left, top) { drawLayer(gL) }

        // Pass 2: the items in the selection colour, bent the same way.
        yL.renderEffect = LensFx.effect(ys, p, glyphs = true).asComposeRenderEffect()
        yL.record(dens, layoutDirection, IntSize(lw, lh)) {
            translate(-left, -top) { items(true, w, h) }
        }
        translate(left, top) { drawLayer(yL) }
    }
}
