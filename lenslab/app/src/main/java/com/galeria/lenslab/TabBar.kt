package com.galeria.lenslab

import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where everything sits, in screen pixels (left to right, whatever the language). */
@Immutable
data class BarGeom(
    val bar: Rect,
    val search: Rect,
    val pad: Float,
    val tabW: Float,
    val centers: List<Float>,
    val dp: Float,
)

/**
 * The iOS 26 Photos tab bar (Library | Collections, and Search on its own) with the moving glass
 * lens. Same size and place as the bar in Photos: 182 × 58 dp, 20 dp from the side, 10 dp above
 * the navigation bar; the search circle is 58 dp.
 */
@Composable
fun LensTabBar(backdrop: Backdrop, motion: LensMotion, cfg: LabConfig, pal: Pal, words: Words) {
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val rtl = dir == LayoutDirection.Rtl
    val view = LocalView.current
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val measurer = rememberTextMeasurer()
    val labels = remember(words.he, measurer, dir) {
        listOf(
            measurer.measure(words.library, Type.tab, layoutDirection = dir, density = density),
            measurer.measure(words.collections, Type.tab, layoutDirection = dir, density = density),
        )
    }
    val lib = rememberVectorPainter(Sym.library)
    val col = rememberVectorPainter(Sym.collections)
    val search = rememberVectorPainter(Sym.search)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val geom = remember(w, h, navBottom, rtl, density.density) {
            val dp = density.density
            val side = 20f * dp
            val bw = 182f * dp
            val bh = 58f * dp
            val circ = 58f * dp
            val bottom = h - navBottom - 10f * dp
            val bl = if (rtl) w - side - bw else side
            val bar = Rect(bl, bottom - bh, bl + bw, bottom)
            val sl = if (rtl) side else w - side - circ
            val searchRect = Rect(sl, bottom - circ, sl + circ, bottom)
            val pad = 4f * dp
            val tabW = (bw - 2f * pad) / 2f
            val centers = List(2) { i -> if (rtl) bar.right - pad - tabW * (i + .5f) else bar.left + pad + tabW * (i + .5f) }
            BarGeom(bar, searchRect, pad, tabW, centers, dp).also {
                motion.layout(it.centers.toFloatArray(), it.tabW, dp)
            }
        }
        LaunchedEffect(geom) {
            val b = geom.bar
            Log.i(
                Fx.TAG,
                "geom bar=${b.left.toInt()},${b.top.toInt()},${b.right.toInt()},${b.bottom.toInt()} " +
                    "tab0=${geom.centers[0].toInt()} tab1=${geom.centers[1].toInt()} cy=${b.center.y.toInt()} " +
                    "search=${geom.search.center.x.toInt()} agsl=${Fx.agsl}",
            )
        }
        DisposableEffect(view) {
            motion.onCross = { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            onDispose { motion.onCross = null }
        }
        // The frame loop runs only while something moves; at rest it waits for a touch.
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
                }
            }
        }

        Spacer(Modifier.fillMaxSize().graphicsLayer().then(LensBarElement(backdrop, geom, motion, cfg, pal, lib, col, search, labels)))

        val g = rememberUpdatedState(geom)
        with(density) {
            Box(
                Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset(geom.bar.left.roundToInt(), geom.bar.top.roundToInt()) }
                    .size(geom.bar.width.toDp(), geom.bar.height.toDp())
                    .pointerInput(motion) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            motion.press(g.value.bar.left + down.position.x)
                            down.consume()
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    motion.drag(g.value.bar.left + ch.position.x)
                                    ch.consume()
                                }
                            } finally {
                                motion.release()
                            }
                        }
                    }
            )
        }
    }
}

private data class LensBarElement(
    val backdrop: Backdrop,
    val geom: BarGeom,
    val motion: LensMotion,
    val cfg: LabConfig,
    val pal: Pal,
    val lib: Painter,
    val col: Painter,
    val search: Painter,
    val labels: List<TextLayoutResult>,
) : ModifierNodeElement<LensBarNode>() {
    override fun create() = LensBarNode(this)
    override fun update(node: LensBarNode) = node.update(this)
    override fun InspectorInfo.inspectableProperties() { name = "lensBar" }
}

private class LensBarNode(var e: LensBarElement) : Modifier.Node(), DrawModifierNode {
    // 0 bar blur, 1 bar, 2 search blur, 3 search, 4 lens glass, 5 lens glyphs
    private var layers: Array<GraphicsLayer>? = null
    // Typed Any so nothing touches the RuntimeShader class on Android 11–12.
    private var bezel: Array<Any?> = arrayOf(null, null)
    private var lensBg: Any? = null
    private var lensFg: Any? = null
    private val glassKey = arrayOfNulls<Any>(2)
    private val glassFx = arrayOfNulls<androidx.compose.ui.graphics.RenderEffect>(2)
    private val p = LensParams()
    private val listener: () -> Unit = { if (isAttached) invalidateDraw() }

    fun update(n: LensBarElement) {
        if (n.backdrop !== e.backdrop) {
            e.backdrop.remove(listener)
            if (isAttached) n.backdrop.add(listener)
        }
        if (n.pal != e.pal || n.geom != e.geom) {
            glassKey.fill(null)
        }
        e = n
        invalidateDraw()
    }

    override fun onAttach() {
        val g = requireGraphicsContext()
        layers = Array(6) { g.createGraphicsLayer() }.also { it[4].clip = true; it[5].clip = true }
        e.backdrop.add(listener)
        if (Build.VERSION.SDK_INT >= 33) {
            bezel = arrayOf(Fx.newBezel(), Fx.newBezel())
            lensBg = Fx.newLens()
            lensFg = Fx.newLens()
        }
    }

    override fun onDetach() {
        e.backdrop.remove(listener)
        val g = requireGraphicsContext()
        layers?.forEach { g.releaseGraphicsLayer(it) }
        layers = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val ls = layers ?: return
        val src = e.backdrop.layer ?: return
        val g = e.geom
        val pal = e.pal

        // The bar and the search button: blurred, saturated page with a bent rim, tint, light rim.
        glass(src, ls[0], ls[1], g.bar, 0)
        glass(src, ls[2], ls[3], g.search, 1)
        translate(g.bar.left, g.bar.top) { drawLayer(ls[1]) }
        translate(g.search.left, g.search.top) {
            drawLayer(ls[3])
            searchIcon()
        }
        translate(g.bar.left, g.bar.top) { tabs(pal.glyph) }

        lens(src, ls)
    }

    private fun DrawScope.searchIcon() {
        val g = e.geom
        val s = 23f * g.dp
        translate((g.search.width - s) / 2f, (g.search.height - s) / 2f) {
            with(e.search) { draw(Size(s, s), colorFilter = ColorFilter.tint(e.pal.glyph)) }
        }
    }

    /** Icon over label for both tabs, in bar coordinates, in one colour. */
    private fun DrawScope.tabs(c: Color) {
        val g = e.geom
        val dp = g.dp
        val boxW = 27f * dp
        val boxH = 24f * dp
        for (i in 0..1) {
            val cx = g.centers[i] - g.bar.left
            val painter = if (i == 0) e.lib else e.col
            val label = e.labels[i]
            val total = boxH + dp + label.size.height
            val top = (g.bar.height - total) / 2f
            val isz = painter.intrinsicSize
            val sc = min(boxW / isz.width, boxH / isz.height)
            val iw = isz.width * sc
            val ih = isz.height * sc
            translate(cx - iw / 2f, top + (boxH - ih) / 2f) {
                with(painter) { draw(Size(iw, ih), colorFilter = ColorFilter.tint(c)) }
            }
            drawText(label, color = c, topLeft = Offset(cx - label.size.width / 2f, top + boxH + dp))
        }
    }

    private fun capsule(w: Float, h: Float) = Path().apply {
        addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(h / 2f)))
    }

    private fun DrawScope.glass(src: GraphicsLayer, blurL: GraphicsLayer, outL: GraphicsLayer, r: Rect, which: Int) {
        val pal = e.pal
        val dp = e.geom.dp
        val w = r.width
        val h = r.height
        val blurPx = e.cfg.barBlur.value * dp
        val pad = max(8f, blurPx * 2.5f).roundToInt()
        if (Fx.blur) {
            val key = listOf(w, h, blurPx, pal.barSaturation, Fx.agsl)
            if (key != glassKey[which] || glassFx[which] == null) {
                var inner: android.graphics.RenderEffect? = null
                val sh = bezel[which]
                if (Build.VERSION.SDK_INT >= 33 && sh != null) {
                    val bz = min(20f * dp, min(w, h) * .36f)
                    inner = Fx.bezel(sh as RuntimeShader, pad.toFloat(), w, h, h / 2f, bz, bz * .85f * .55f)
                }
                glassFx[which] = Fx.glass(blurPx, pal.barSaturation, inner).asComposeRenderEffect()
                glassKey[which] = key
            }
            if (blurL.renderEffect !== glassFx[which]) blurL.renderEffect = glassFx[which]
            blurL.record(IntSize(w.roundToInt() + pad * 2, h.roundToInt() + pad * 2)) {
                translate(-r.left + pad, -r.top + pad) { drawLayer(src) }
            }
        }
        outL.record(IntSize(w.roundToInt(), h.roundToInt())) {
            val path = capsule(w, h)
            clipPath(path) {
                if (Fx.blur) {
                    translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(blurL) }
                    drawRect(pal.barTint)
                } else {
                    drawRect(pal.barTint.copy(alpha = max(pal.barTint.alpha, .92f)))
                }
                val a = pal.barRim
                drawPath(
                    path,
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = a), .32f to Color.White.copy(alpha = a * .18f),
                        .68f to Color.White.copy(alpha = a * .14f), 1f to Color.White.copy(alpha = a * .7f),
                        start = Offset.Zero, end = Offset(w, h),
                    ),
                    style = Stroke(width = 2.2f * dp),
                )
                drawPath(path, color = Color.White.copy(alpha = .10f), style = Stroke(width = 9f * dp))
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun DrawScope.lens(src: GraphicsLayer, ls: Array<GraphicsLayer>) {
        val g = e.geom
        val cfg = e.cfg
        val pal = e.pal
        val m = e.motion
        val dp = g.dp
        val lift = m.lift.coerceIn(-.2f, 1.25f)
        val lift01 = lift.coerceIn(0f, 1f)
        val st = m.stretch
        val s = abs(st)

        // Resting pill: one tab, 4 dp inside the bar. Lifted lens: wider than the tab and taller
        // than the bar (measured on iPhone: 1.17 × tab, 1.14 × bar), a capsule with slightly fuller ends.
        // Moving: a little longer and flatter, and closer to an ellipse (as in the mid-move shot).
        val restW = g.tabW
        val restH = g.bar.height - 2f * g.pad
        val w = lerp(restW, g.tabW * cfg.liftW.value, lift) * (1f + .55f * s)
        val h = lerp(restH, g.bar.height * cfg.liftH.value, lift) * (1f - .30f * s)
        val cx = m.x
        val cy = g.bar.center.y
        val ry = h / 2f
        val rx = lerp(h / 2f, w / 2f, (cfg.round.value * lift01 + .9f * s).coerceIn(0f, 1f)).coerceAtMost(w / 2f)

        val bgSh = lensBg
        val fgSh = lensFg
        if (Build.VERSION.SDK_INT < 33 || bgSh == null || fgSh == null) {
            // No AGSL: a plain pill that grows, without bending what is under it.
            val path = Path().apply { addRoundRect(RoundRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, CornerRadius(rx, ry))) }
            clipPath(path) {
                drawRect(pal.pill.copy(alpha = pal.pill.alpha * (1f - lift01)))
                drawRect(Color.White.copy(alpha = .08f * lift01))
                translate(g.bar.left, g.bar.top) { tabs(pal.accent) }
            }
            drawPath(path, Color.White.copy(alpha = .25f * lift01), style = Stroke(1.2f * dp))
            return
        }

        val margin = max(cfg.refraction.value * dp * 1.6f, 16f * dp) + 12f * dp
        val left = floor(cx - w / 2f - margin)
        val top = floor(cy - h / 2f - margin)
        val lw = ceil(w + 2f * margin).toInt() + 1
        val lh = ceil(h + 2f * margin).toInt() + 1

        // The light turns as the lens travels along the bar and tips with its speed.
        val phase = (cx - g.bar.center.x) / g.bar.width * 1.4f + st * 1.2f
        val angle = -.785f + phase

        p.width = lw.toFloat(); p.height = lh.toFloat()
        p.cx = cx - left; p.cy = cy - top
        p.hw = w / 2f; p.hh = h / 2f
        p.rx = rx; p.ry = ry
        p.zoom = 1f + (cfg.zoom.value - 1f) * lift01
        p.refr = cfg.refraction.value * dp * lift01
        p.band = min(w, h) / 2f * cfg.band.value
        p.disp = cfg.dispersion.value * lift01 * (1f + .5f * s)
        p.lx = cos(angle); p.ly = sin(angle)
        p.spec = cfg.highlight.value
        p.dp = dp
        p.tr = pal.pill.red; p.tg = pal.pill.green; p.tb = pal.pill.blue
        p.ta = pal.pill.alpha * (1f - lift01)
        p.lift = lift01
        p.shadow = cfg.shadow.value * lift01 * pal.shadowScale

        // Pass 0: the glass, over everything under it (page, bar glass, search button).
        val glassL = ls[4]
        glassL.renderEffect = Fx.lens(bgSh as RuntimeShader, p, fg = false).asComposeRenderEffect()
        glassL.record(IntSize(lw, lh)) {
            translate(-left, -top) {
                drawLayer(src)
                translate(g.bar.left, g.bar.top) { drawLayer(ls[1]) }
                translate(g.search.left, g.search.top) {
                    drawLayer(ls[3])
                    searchIcon()
                }
            }
        }
        translate(left, top) { drawLayer(glassL) }

        // Pass 1: the tab glyphs in the selection colour, bent the same way.
        val glyphL = ls[5]
        glyphL.renderEffect = Fx.lens(fgSh as RuntimeShader, p, fg = true).asComposeRenderEffect()
        glyphL.record(IntSize(lw, lh)) {
            translate(-left + g.bar.left, -top + g.bar.top) { tabs(pal.accent) }
        }
        translate(left, top) { drawLayer(glyphL) }
    }
}
