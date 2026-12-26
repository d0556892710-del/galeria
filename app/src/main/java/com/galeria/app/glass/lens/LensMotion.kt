package com.galeria.app.glass.lens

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
 * The lens's motion: three damped springs integrated with the real frame time, so the result is
 * the same at 60, 90 or 120 Hz.
 *  - x: the lens centre. Follows the finger while held (stiff, slight lag), then springs to the
 *    chosen item. Past the first and last item it is rubber-banded.
 *  - lift: 0 = the flat selection pill, 1 = the lifted glass lens. Lifted while touched or
 *    travelling, lands on arrival; under-damped, so it wobbles like jelly.
 *  - stretch: follows the speed; the lens gets longer and flatter while it moves.
 * Only x, lift and stretch are state, read while drawing, so a frame redraws the lens alone.
 */
@Stable
class LensMotion(private val cfg: LensConfig) {
    var x by mutableFloatStateOf(0f); private set
    var lift by mutableFloatStateOf(0f); private set
    var stretch by mutableFloatStateOf(0f); private set
    /** iPhone's bubble gets lower while it moves fast and springs taller as it stops: height x (1 + squash). */
    var squash by mutableFloatStateOf(0f); private set
    var selected by mutableIntStateOf(0); private set

    var pressed = false; private set
    private var vx = 0f
    private var vLift = 0f
    private var vStretch = 0f
    private var sqU = 0f
    private var sqY = 0f
    private var sqV = 0f
    private var targetX = 0f
    private var dragX = 0f
    private var hold = 0f
    private var centers = floatArrayOf(0f)
    private var itemW = 1f
    private var density = 1f
    private var placed = false
    private var under = -1

    /** Keep the lens lifted without a finger (the bubble preview on the Glass page). */
    var holdLift = false
        set(v) { if (field != v) { field = v; wake.trySend(Unit) } }

    /** The finger crossed into another item (for a light haptic tick). */
    var onCross: (() -> Unit)? = null
    /** The finger was lifted on item i (also when it is already the selected one). */
    var onRelease: ((Int) -> Unit)? = null

    val wake = Channel<Unit>(Channel.CONFLATED)

    fun layout(itemCenters: FloatArray, itemWidth: Float, dens: Float) {
        if (itemCenters.isEmpty()) return
        val moved = placed && (itemCenters.size != centers.size || itemW != itemWidth)
        centers = itemCenters; itemW = itemWidth; density = dens
        selected = selected.coerceIn(0, centers.lastIndex)
        targetX = centers[selected]
        if (!placed || moved || (!pressed && atRest())) {
            x = targetX; vx = 0f; placed = true
        }
        wake.trySend(Unit)
    }

    /** The selection changed from outside: travel there (or jump, before the first layout). */
    fun select(i: Int, animate: Boolean = true) {
        if (i == selected && placed) return
        // Before the first layout there are no items yet (centers is a single placeholder): keep the
        // index as it is, layout fits it in.
        // Clamping it to 0 here put the lens on the first item ("Years" on a page showing All).
        selected = if (!placed) i.coerceAtLeast(0) else i.coerceIn(0, centers.lastIndex)
        if (!placed) return
        targetX = centers[selected.coerceIn(0, centers.lastIndex)]
        if (!animate) {
            x = targetX; vx = 0f
        }
        wake.trySend(Unit)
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
        selected = i
        onRelease?.invoke(i)
        wake.trySend(Unit)
    }

    private fun nearest(px: Float): Int {
        var best = 0
        for (i in centers.indices) if (abs(centers[i] - px) < abs(centers[best] - px)) best = i
        return best
    }

    /** Past the ends the lens follows less and less, up to a fifth of an item. */
    private fun rubber(px: Float): Float {
        val lo = centers.minOrNull() ?: 0f
        val hi = centers.maxOrNull() ?: 0f
        val lim = itemW * .2f
        fun band(over: Float) = lim * (1f - 1f / (over / lim * .55f + 1f))
        return when {
            px < lo -> lo - band(lo - px)
            px > hi -> hi + band(px - hi)
            else -> px
        }
    }

    fun atRest(): Boolean = !pressed && hold <= 0f &&
        abs(x - targetX) < .25f && abs(vx) < 2f &&
        abs(lift - liftTarget(x)) < .002f && abs(vLift) < .01f &&
        abs(stretch) < .002f && abs(vStretch) < .01f

    private fun liftTarget(cx: Float): Float =
        if (holdLift || (cfg.enabled && (pressed || hold > 0f || abs(cx - targetX) > itemW * .14f))) 1f else 0f

    private fun lt0(cx: Float) = liftTarget(cx) == 0f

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
        val stretchAmt = if (cfg.enabled) cfg.stretch.value else 0f
        repeat(n) {
            val tx = if (pressed) dragX else targetX
            val k = if (pressed) 950f else kMove
            val z = if (pressed) .9f else zMove
            vx += (-k * (cx - tx) - 2f * z * sqrt(k) * vx) * h
            cx += vx * h

            if (!pressed) hold -= h
            val lt = liftTarget(cx)
            vLift += (-kLift * (cl - lt) - 2f * zLift * sqrt(kLift) * vLift) * h
            cl += vLift * h

            val st = (vx / density / 900f).coerceIn(-1f, 1f) * stretchAmt
            vStretch += (-420f * (cs - st) - 2f * .42f * sqrt(420f) * vStretch) * h
            cs += vStretch * h

            // Fitted to the recording: the speed (dp/s), 0.12 s late, drives a 1.5 Hz spring.
            sqU += (abs(vx) / density - sqU) * (h / .12f)
            sqV += (88.83f * (sqU - sqY) - 5.655f * sqV) * h
            sqY += sqV * h
        }
        if (cl <= .002f && lt0(cx)) { sqU = 0f; sqY = 0f; sqV = 0f }
        squash = (-1.175e-4f * sqY - 4.81e-5f * sqV).coerceIn(-.145f, .09f)
        if (!pressed && hold <= 0f && abs(cx - targetX) < .25f && abs(vx) < 2f) {
            cx = targetX; vx = 0f
        }
        val lt = liftTarget(cx)
        if (abs(cl - lt) < .002f && abs(vLift) < .01f) {
            cl = lt; vLift = 0f
        }
        if (abs(cs) < .002f && abs(vStretch) < .01f && abs(vx) < 2f) {
            cs = 0f; vStretch = 0f
        }
        x = cx; lift = cl; stretch = cs
    }
}
