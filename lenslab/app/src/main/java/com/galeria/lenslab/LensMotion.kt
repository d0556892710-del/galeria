package com.galeria.lenslab

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * The lens's motion: three damped springs integrated every frame with the real frame time, so
 * the result is the same at 60, 90 or 120 Hz.
 *
 *  - x: the lens centre. Follows the finger while held (stiff, slight lag), then springs to
 *    the chosen tab. Past the ends it is rubber-banded.
 *  - lift: 0 = the flat selection pill, 1 = the lifted glass lens. Lifted while touched or
 *    travelling, lands when it arrives. Under-damped, so it wobbles like jelly when it lands.
 *  - stretch: follows the speed; the lens gets longer and flatter while it moves, and wobbles
 *    back when it stops.
 *
 * Only x, lift and stretch are state; drawing reads them, so a frame redraws the bar alone.
 */
@Stable
class LensMotion(private val cfg: LabConfig) {
    var x by mutableFloatStateOf(0f); private set
    var lift by mutableFloatStateOf(0f); private set
    var stretch by mutableFloatStateOf(0f); private set
    var selected by mutableIntStateOf(0); private set

    var pressed = false; private set
    private var vx = 0f
    private var vLift = 0f
    private var vStretch = 0f
    private var targetX = 0f
    private var dragX = 0f
    private var hold = 0f
    private var centers = floatArrayOf(0f, 1f)
    private var tabW = 1f
    private var density = 1f
    private var placed = false
    private var under = -1

    /** Called when the finger crosses into another tab (a light haptic tick). */
    var onCross: (() -> Unit)? = null
    /** Called when a new tab is chosen. */
    var onSelect: ((Int) -> Unit)? = null

    val wake = Channel<Unit>(Channel.CONFLATED)

    fun layout(tabCenters: FloatArray, tabWidth: Float, dens: Float) {
        centers = tabCenters; tabW = tabWidth; density = dens
        targetX = centers[selected.coerceIn(0, centers.lastIndex)]
        if (!placed || (!pressed && atRest())) {
            x = targetX; vx = 0f; placed = true
        }
        wake.trySend(Unit)
    }

    /** Start on tab [i] without animating (before or after layout). */
    fun jumpTo(i: Int) {
        selected = i.coerceIn(0, 1)
        if (placed) {
            targetX = centers[selected.coerceIn(0, centers.lastIndex)]; x = targetX; vx = 0f
        }
    }

    fun press(px: Float) {
        pressed = true
        dragX = rubber(px)
        under = nearest(dragX)
        wake.trySend(Unit)
    }

    fun drag(px: Float) {
        if (!pressed) return
        dragX = rubber(px)
        val u = nearest(dragX)
        if (u != under) {
            under = u; onCross?.invoke()
        }
        wake.trySend(Unit)
    }

    fun release() {
        if (!pressed) return
        pressed = false
        val i = nearest(dragX)
        targetX = centers[i]
        hold = .12f
        if (i != selected) {
            selected = i; onSelect?.invoke(i)
        }
        wake.trySend(Unit)
    }

    private fun nearest(px: Float): Int {
        var best = 0
        for (i in centers.indices) if (abs(centers[i] - px) < abs(centers[best] - px)) best = i
        return best
    }

    /** Past the first or last tab the lens follows less and less, up to a fifth of a tab. */
    private fun rubber(px: Float): Float {
        val lo = centers.minOrNull() ?: 0f
        val hi = centers.maxOrNull() ?: 0f
        val lim = tabW * .2f
        fun band(over: Float) = lim * (1f - 1f / (over / lim * .55f + 1f))
        return when {
            px < lo -> lo - band(lo - px)
            px > hi -> hi + band(px - hi)
            else -> px
        }
    }

    fun atRest(): Boolean = !pressed && hold <= 0f &&
        abs(x - targetX) < .25f && abs(vx) < 2f &&
        abs(lift) < .002f && abs(vLift) < .01f &&
        abs(stretch) < .002f && abs(vStretch) < .01f

    fun step(frameSeconds: Float) {
        val dt = frameSeconds * cfg.timeScale
        if (dt <= 0f) return
        val n = ceil(dt * 480f).toInt().coerceIn(1, 32)
        val h = dt / n
        var cx = x
        var cl = lift
        var cs = stretch
        val kMove = cfg.moveK.value
        val zMove = cfg.moveDamp.value
        val kLift = cfg.liftK.value
        val zLift = cfg.liftDamp.value
        val stretchAmt = cfg.stretch.value
        repeat(n) {
            val tx = if (pressed) dragX else targetX
            val k = if (pressed) 950f else kMove
            val z = if (pressed) .9f else zMove
            vx += (-k * (cx - tx) - 2f * z * sqrt(k) * vx) * h
            cx += vx * h

            if (!pressed) hold -= h
            val far = abs(cx - targetX) > tabW * .14f
            val lt = if (pressed || far || hold > 0f) 1f else 0f
            vLift += (-kLift * (cl - lt) - 2f * zLift * sqrt(kLift) * vLift) * h
            cl += vLift * h

            val st = (vx / density / 900f).coerceIn(-1f, 1f) * stretchAmt
            vStretch += (-420f * (cs - st) - 2f * .42f * sqrt(420f) * vStretch) * h
            cs += vStretch * h
        }
        if (!pressed && hold <= 0f && abs(cx - targetX) < .25f && abs(vx) < 2f) {
            cx = targetX; vx = 0f
        }
        val lt = if (pressed || hold > 0f || abs(cx - targetX) > tabW * .14f) 1f else 0f
        if (abs(cl - lt) < .002f && abs(vLift) < .01f) {
            cl = lt; vLift = 0f
        }
        if (abs(cs) < .002f && abs(vStretch) < .01f && abs(vx) < 2f) {
            cs = 0f; vStretch = 0f
        }
        x = cx; lift = cl; stretch = cs
    }
}

