package com.galeria.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Star ratings (1–5), as on iPhone with "Show Rating Controls" on: a ★ button in the viewer and a
 * small ★ on rated photos in the grid. Kept on the phone.
 */
object Ratings {
    val map = mutableStateMapOf<Long, Int>()
    /** The profile sheet's "Show Rating Controls". */
    var show by mutableStateOf(false)
    private var loaded = false
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ratings", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        prefs(ctx).all.forEach { (k, v) -> val id = k.toLongOrNull(); val n = v as? Int; if (id != null && n != null) map[id] = n }
    }

    fun set(ctx: Context, id: Long, stars: Int) {
        if (stars in 1..5) { map[id] = stars; prefs(ctx).edit().putInt(id.toString(), stars).apply() }
        else { map.remove(id); prefs(ctx).edit().remove(id.toString()).apply() }
    }
}
