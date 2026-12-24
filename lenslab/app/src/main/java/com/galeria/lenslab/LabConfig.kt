package com.galeria.lenslab

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** One adjustable value of the lens, with its range and a short label. */
@Stable
class Knob(val key: String, val label: String, val min: Float, val max: Float, val def: Float, val decimals: Int = 2) {
    var value by mutableFloatStateOf(def)
    fun text(): String = String.format(Locale.US, "%.${decimals}f", value)
}

/**
 * Every number that shapes the lens, live-adjustable from the Lab panel and kept between runs,
 * so the right values can be found on the phone itself and then copied into Photos.
 */
@Stable
class LabConfig {
    val zoom = Knob("zoom", "Magnification", 1f, 1.6f, 1.2f)
    val refraction = Knob("refr", "Rim refraction (dp)", 0f, 40f, 22f, 1)
    val band = Knob("band", "Bevel width", .15f, 1f, .42f)
    val dispersion = Knob("disp", "Rainbow (dispersion)", 0f, 1f, .5f)
    val highlight = Knob("spec", "Highlights", 0f, 1.6f, 1f)
    val liftW = Knob("liftW", "Lifted width (× tab)", 1f, 1.45f, 1.17f)
    val liftH = Knob("liftH", "Lifted height (× bar)", 1f, 1.45f, 1.14f)
    val round = Knob("round", "Lifted roundness (capsule → ellipse)", 0f, 1f, .3f)
    val stretch = Knob("stretch", "Stretch while moving", 0f, 1f, .28f)
    val moveK = Knob("moveK", "Move spring (stiffness)", 100f, 900f, 330f, 0)
    val moveDamp = Knob("moveD", "Move damping", .4f, 1.1f, .8f)
    val liftK = Knob("liftK", "Lift spring (stiffness)", 150f, 1200f, 520f, 0)
    val liftDamp = Knob("liftD", "Lift damping (jelly)", .3f, 1f, .6f)
    val shadow = Knob("shadow", "Shadow", 0f, .5f, .16f)
    val barBlur = Knob("blur", "Bar blur (dp)", 0f, 30f, 14f, 1)

    val knobs = listOf(zoom, refraction, band, dispersion, highlight, liftW, liftH, round, stretch, moveK, moveDamp, liftK, liftDamp, shadow, barBlur)

    /** 1 = real time; the CI test uses slow motion to catch frames in the middle of a move. */
    var timeScale by mutableFloatStateOf(1f)
    var showStats by mutableStateOf(true)
    var force120 by mutableStateOf(true)

    fun load(c: Context) {
        val p = c.getSharedPreferences("lab", Context.MODE_PRIVATE)
        // Values saved under older defaults are dropped, so a new version starts from its own.
        if (p.getInt("defaults", 0) == DEFAULTS) {
            knobs.forEach { it.value = p.getFloat(it.key, it.def).coerceIn(it.min, it.max) }
        }
        showStats = p.getBoolean("stats", true)
        force120 = p.getBoolean("force120", true)
    }

    fun save(c: Context) {
        val e = c.getSharedPreferences("lab", Context.MODE_PRIVATE).edit()
        knobs.forEach { e.putFloat(it.key, it.value) }
        e.putInt("defaults", DEFAULTS).putBoolean("stats", showStats).putBoolean("force120", force120).apply()
    }

    fun reset() = knobs.forEach { it.value = it.def }

    private companion object {
        const val DEFAULTS = 3
    }

    /** The current values as one line, to paste back into the chat. */
    fun summary(): String = knobs.joinToString("  ") { "${it.key}=${it.text()}" }
}
