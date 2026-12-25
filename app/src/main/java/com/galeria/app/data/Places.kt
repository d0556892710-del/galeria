package com.galeria.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * Place names and small maps for photos with a location, like the iPhone's Info panel and the
 * viewer's title ("בני ברק - הפועל המזרחי א'"). Names come from Android's geocoder in the app's
 * language; maps are OpenStreetMap's own tiles (turned to a night map in dark mode). Both are
 * cached on the phone, so each place is looked up once.
 */
object Places {
    private val names = ConcurrentHashMap<String, String>()
    private fun key(lat: Double, lon: Double, lang: String) = "%.4f,%.4f,%s".format(Locale.US, lat, lon, lang)

    /** The name iPhone shows: city - neighbourhood (or the city, or the region). Null offline / unknown. */
    suspend fun name(ctx: Context, lat: Double, lon: Double): String? {
        val loc = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
        val k = key(lat, lon, loc.language)
        names[k]?.let { return it.ifEmpty { null } }
        val prefs = ctx.getSharedPreferences("places", Context.MODE_PRIVATE)
        prefs.getString(k, null)?.let { names[k] = it; return it.ifEmpty { null } }
        if (!Geocoder.isPresent()) return null
        val a = runCatching { lookup(Geocoder(ctx, loc), lat, lon) }.getOrNull() ?: return null
        val city = a.locality ?: a.subAdminArea ?: a.adminArea
        val part = a.subLocality?.takeIf { it != city }
        val n = when {
            city != null && part != null -> "$city - $part"
            city != null -> city
            else -> a.countryName ?: ""
        }
        names[k] = n; prefs.edit().putString(k, n).apply()
        return n.ifEmpty { null }
    }

    private suspend fun lookup(g: Geocoder, lat: Double, lon: Double): Address? =
        if (Build.VERSION.SDK_INT >= 33) suspendCancellableCoroutine { c ->
            g.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(list: MutableList<Address>) { if (c.isActive) c.resume(list.firstOrNull()) }
                override fun onError(msg: String?) { if (c.isActive) c.resume(null) }
            })
        } else withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION") g.getFromLocation(lat, lon, 1)?.firstOrNull()
        }

    /**
     * A map of [w]×[h] px centred on the place, at street level (zoom 15). The place itself sits at
     * the returned point. Null when there is no network and nothing cached.
     */
    suspend fun map(ctx: Context, lat: Double, lon: Double, w: Int, h: Int, dark: Boolean, zoom: Int = 15): Bitmap? = withContext(Dispatchers.IO) {
        if (w <= 0 || h <= 0) return@withContext null
        val style = "osm"
        val tile = 512 // 256 px tiles drawn twice as large, so the street names can be read
        val n = 1 shl zoom
        val px = (lon + 180.0) / 360.0 * n * tile
        val latR = lat * PI / 180.0
        val py = (1.0 - ln(tan(latR) + 1.0 / cos(latR)) / PI) / 2.0 * n * tile
        val left = px - w / 2.0; val top = py - h / 2.0
        val x0 = floor(left / tile).toInt(); val x1 = floor((left + w) / tile).toInt()
        val y0 = floor(top / tile).toInt(); val y1 = floor((top + h) / tile).toInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(if (dark) 0xFF2B2B2D.toInt() else 0xFFF2EFE9.toInt())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            // Night map: colours inverted and turned back round the colour wheel (water stays blue,
            // parks green), then dimmed to the grey of iPhone's dark map.
            if (dark) colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
                set(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))
                postConcat(hueRotate180())
                postConcat(android.graphics.ColorMatrix(floatArrayOf(.82f, 0f, 0f, 0f, 6f, 0f, .82f, 0f, 0f, 6f, 0f, 0f, .82f, 0f, 8f, 0f, 0f, 0f, 1f, 0f)))
            })
        }
        var any = false
        for (ty in y0..y1) for (tx in x0..x1) {
            if (ty < 0 || ty >= n) continue
            val b = tile(ctx, style, zoom, ((tx % n) + n) % n, ty) ?: continue
            // Drawn at the tile's place and size, whatever size the server sent (256 or 512 px).
            val x = (tx * tile - left).toFloat(); val y = (ty * tile - top).toFloat()
            c.drawBitmap(b, null, android.graphics.RectF(x, y, x + tile, y + tile), paint)
            b.recycle(); any = true
        }
        if (any) out else { out.recycle(); null }
    }

    /** A hue rotation by 180°, keeping brightness (the standard luminance-preserving matrix). */
    private fun hueRotate180(): android.graphics.ColorMatrix {
        val c = -1f; val s = 0f
        val lr = .213f; val lg = .715f; val lb = .072f
        return android.graphics.ColorMatrix(floatArrayOf(
            lr + c * (1 - lr) + s * (-lr), lg + c * (-lg) + s * (-lg), lb + c * (-lb) + s * (1 - lb), 0f, 0f,
            lr + c * (-lr) + s * .143f, lg + c * (1 - lg) + s * .14f, lb + c * (-lb) + s * (-.283f), 0f, 0f,
            lr + c * (-lr) + s * (-(1 - lr)), lg + c * (-lg) + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))
    }

    private fun tile(ctx: Context, style: String, z: Int, x: Int, y: Int): Bitmap? {
        val f = File(ctx.cacheDir, "maptiles/${style.replace('/', '_')}/$z/$x/$y.png")
        if (f.length() > 0) BitmapFactory.decodeFile(f.path)?.let { return it }
        return runCatching {
            val c = (URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 8000
                setRequestProperty("User-Agent", "Photos-Android (com.galeria.app)")
            }
            try {
                if (c.responseCode != 200) return null
                val bytes = c.inputStream.use { it.readBytes() }
                f.parentFile?.mkdirs(); f.writeBytes(bytes)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } finally { c.disconnect() }
        }.getOrNull()
    }
}
