package com.galeria.app.glass.lens

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * One frame of a lens placed by the caller, for controls with their own layout and motion (a camera
 * mode capsule whose row scrolls, say). [LensSelector] does all of this by itself for equal items.
 * Coordinates are those of the DrawScope the lens is drawn into.
 */
class GlassLensFrame {
    /** Centre of the lens. */
    var cx = 0f
    var cy = 0f
    /** The lens's size right now (already grown by lift and stretched by speed). */
    var width = 0f
    var height = 0f
    /** Corner radii: height / 2 = capsule; width / 2 = ellipse. */
    var cornerX = 0f
    var cornerY = 0f
    /** 0 = the resting selection pill, 1 = the lifted glass lens. */
    var lift = 0f
    /** Signed speed stretch (−1…1); turns the light a little in the direction of travel. */
    var stretch = 0f
    /** Extra turn of the light, radians (e.g. by where the lens is along its bar). */
    var lightTurn = 0f
}

/** The two layers and shaders one lens needs. Remember one per lens with [rememberGlassLensState]. */
class GlassLensState internal constructor(internal val glass: GraphicsLayer, internal val glyphs: GraphicsLayer) {
    internal val glassShader: Any? = LensFx.newShader()
    internal val glyphShader: Any? = LensFx.newShader()
    internal val params = LensParams()
}

@Composable
fun rememberGlassLensState(): GlassLensState {
    val a = rememberGraphicsLayer()
    val b = rememberGraphicsLayer()
    return remember(a, b) { a.clip = true; b.clip = true; GlassLensState(a, b) }
}

/**
 * Draws the lens of [f]: pass 1 bends [under] (everything beneath the lens: the picture and the
 * control's own glass), pass 2 bends [glyphs] (the labels/icons in the selection colour), so only
 * what is under the lens takes that colour. Without AGSL (Android 12 and older) a plain pill.
 */
fun DrawScope.drawGlassLens(
    state: GlassLensState,
    f: GlassLensFrame,
    cfg: LensConfig,
    colors: LensColors,
    under: DrawScope.() -> Unit,
    glyphs: DrawScope.() -> Unit,
) {
    val dp = density
    val lift01 = f.lift.coerceIn(0f, 1f)
    val s = abs(f.stretch)
    val w = f.width
    val h = f.height
    val rx = min(f.cornerX, w / 2f)
    val ry = min(f.cornerY, h / 2f)
    val gs = state.glassShader
    val ys = state.glyphShader
    if (Build.VERSION.SDK_INT < 33 || gs == null || ys == null) {
        val path = Path().apply { addRoundRect(RoundRect(f.cx - w / 2f, f.cy - h / 2f, f.cx + w / 2f, f.cy + h / 2f, CornerRadius(rx, ry))) }
        val pill = if (restClear(cfg)) colors.pillClear else colors.pill
        clipPath(path) {
            drawRect(pill.copy(alpha = pill.alpha * (1f - lift01)))
            drawRect(Color.White.copy(alpha = .08f * lift01))
            glyphs()
        }
        drawPath(path, Color.White.copy(alpha = .25f * lift01), style = Stroke(1.2f * dp))
        return
    }
    val margin = max(cfg.refraction.value * dp * 1.6f, 16f * dp) + 12f * dp
    val left = floor(f.cx - w / 2f - margin)
    val top = floor(f.cy - h / 2f - margin)
    val lw = ceil(w + 2f * margin).toInt() + 1
    val lh = ceil(h + 2f * margin).toInt() + 1
    val angle = -.785f + f.lightTurn + f.stretch * 1.2f

    val p = state.params
    p.width = lw.toFloat(); p.height = lh.toFloat()
    p.cx = f.cx - left; p.cy = f.cy - top
    p.hw = w / 2f; p.hh = h / 2f
    p.rx = rx; p.ry = ry
    val rest = restOptics(cfg)
    val clear = restClear(cfg)
    val pill = if (clear) colors.pillClear else colors.pill
    p.zoom = 1f + (cfg.zoom.value - 1f) * lift01
    p.refr = cfg.refraction.value * dp * max(lift01, rest * .7f)
    p.band = min(w, h) / 2f * cfg.band.value
    p.disp = cfg.dispersion.value * max(lift01, rest * .5f) * (1f + .5f * s)
    p.lx = cos(angle); p.ly = sin(angle)
    p.spec = cfg.highlight.value
    p.dp = dp
    p.tr = pill.red; p.tg = pill.green; p.tb = pill.blue
    val curved = !clear && colors.pillAmp > 0f
    p.ta = (if (curved) 1f else pill.alpha) * (1f - lift01)
    p.pillAmp = if (curved) colors.pillAmp else 0f; p.pillPow = colors.pillPow
    p.lift = max(lift01, rest)
    p.shadow = cfg.shadow.value * lift01 * colors.shadowScale
    p.hlBg = 0f

    // A plain Density: reading the density inside a record started from a node's draw scope loops
    // forever in Compose 1.7 (StackOverflowError); [under] and [glyphs] may read it.
    val dens = Density(density, fontScale)
    state.glass.renderEffect = LensFx.effect(gs, p, glyphs = false).asComposeRenderEffect()
    state.glass.record(dens, layoutDirection, IntSize(lw, lh)) { translate(-left, -top) { under() } }
    translate(left, top) { drawLayer(state.glass) }

    state.glyphs.renderEffect = LensFx.effect(ys, p, glyphs = true).asComposeRenderEffect()
    state.glyphs.record(dens, layoutDirection, IntSize(lw, lh)) { translate(-left, -top) { glyphs() } }
    translate(left, top) { drawLayer(state.glyphs) }
}
