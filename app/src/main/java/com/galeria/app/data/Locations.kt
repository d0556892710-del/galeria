package com.galeria.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Where each photo was taken, for the Map in Collections. Read from each photo's EXIF once, in the
 * background, and kept in a small file (id, date modified, lat, lon), so only new or changed photos
 * are read again. Needs the media-location permission; without it every photo reads as unplaced.
 */
object Locations {
    private val known = HashMap<Long, Triple<Long, Float, Float>>()   // id → (date modified, lat, lon); NaN = none
    private var loaded = false
    private var readAllowed = false
    private val _located = MutableStateFlow<Map<Long, DoubleArray>>(emptyMap())
    /** Photos that have a place: id → [lat, lon]. */
    val located: StateFlow<Map<Long, DoubleArray>> = _located

    suspend fun scan(ctx: Context, lib: List<Media>) = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, "locations.bin")
        // Without the media-location permission every photo reads as unplaced: what was read under
        // the other state is dropped when it changes.
        val allowed = ctx.checkSelfPermission(android.Manifest.permission.ACCESS_MEDIA_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!loaded || allowed != readAllowed) { known.clear(); if (!loaded) load(file, allowed); loaded = true; readAllowed = allowed }
        var changed = false
        var sinceSave = 0
        for (m in lib) {
            if (m.isVideo) continue
            val k = known[m.id]
            if (k != null && k.first == m.dateModified) continue
            val ll = runCatching { Metadata.location(ctx, m) }.getOrNull()
            val ok = ll != null && !(ll[0] == 0.0 && ll[1] == 0.0) && ll[0].isFinite() && ll[1].isFinite()
            known[m.id] = Triple(m.dateModified, if (ok) ll!![0].toFloat() else Float.NaN, if (ok) ll!![1].toFloat() else Float.NaN)
            changed = true
            if (++sinceSave >= 200) { publish(lib); save(file); sinceSave = 0 }
        }
        publish(lib)
        if (changed) save(file)
    }

    private fun publish(lib: List<Media>) {
        val ids = lib.mapTo(HashSet()) { it.id }
        val out = HashMap<Long, DoubleArray>()
        for ((id, t) in known) if (id in ids && !t.second.isNaN()) out[id] = doubleArrayOf(t.second.toDouble(), t.third.toDouble())
        _located.value = out
    }

    private fun load(f: File, allowed: Boolean) = runCatching {
        if (!f.exists()) return@runCatching
        DataInputStream(f.inputStream().buffered()).use { d ->
            if (d.readBoolean() != allowed) return@runCatching
            val n = d.readInt()
            repeat(n) { known[d.readLong()] = Triple(d.readLong(), d.readFloat(), d.readFloat()) }
        }
    }

    private fun save(f: File) = runCatching {
        val tmp = File(f.path + ".tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { o ->
            o.writeBoolean(readAllowed)
            o.writeInt(known.size)
            for ((id, t) in known) { o.writeLong(id); o.writeLong(t.first); o.writeFloat(t.second); o.writeFloat(t.third) }
        }
        tmp.renameTo(f)
    }

    /**
     * Where a map of these places should look: the middle of the bulk of them (the outer tenth on
     * each side left out, so one trip abroad does not pull the map away) and how far they spread.
     * Without places: the country of the phone's time zone (Israel here), else the whole world.
     */
    fun frame(places: Collection<DoubleArray>): Frame {
        if (places.isEmpty()) {
            val tz = java.util.TimeZone.getDefault().id
            return if (tz == "Asia/Jerusalem" || tz == "Asia/Tel_Aviv") Frame(31.75, 35.0, 1.9, 1.3) else Frame(25.0, 10.0, 120.0, 60.0)
        }
        val lats = places.map { it[0] }.sorted(); val lons = places.map { it[1] }.sorted()
        fun cut(l: List<Double>) = if (l.size >= 10) l.subList(l.size / 10, l.size - l.size / 10) else l
        val a = cut(lats); val o = cut(lons)
        return Frame((a.first() + a.last()) / 2, (o.first() + o.last()) / 2, (o.last() - o.first()).coerceAtLeast(.02), (a.last() - a.first()).coerceAtLeast(.02))
    }

    /** A centre and a span (degrees of longitude and latitude). */
    data class Frame(val lat: Double, val lon: Double, val spanLon: Double, val spanLat: Double) {
        /** The web-map zoom that fits the span in [w]×[h] px of 512-px tiles, with a margin. */
        fun zoomFor(w: Int, h: Int, min: Int = 2, max: Int = 15): Int {
            val zx = kotlin.math.ln(w * 360.0 / (spanLon * 1.6 * 512)) / kotlin.math.ln(2.0)
            val latR = Math.toRadians(lat)
            val zy = kotlin.math.ln(h * 360.0 * kotlin.math.cos(latR) / (spanLat * 1.6 * 512)) / kotlin.math.ln(2.0)
            return kotlin.math.floor(minOf(zx, zy)).toInt().coerceIn(min, max)
        }
    }
}
