package com.galeria.lenslab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Colours measured from the iPhone screenshots (dark mode): bar ≈ #515156 at 52 % over the page,
 * the resting selection pill ≈ #1C1C1E (darker than the bar), selected glyph ≈ #4796E5,
 * other glyphs ≈ #EBEBEB.
 */
data class Pal(
    val dark: Boolean,
    val page: Color,
    val grouped: Color,
    val cell: Color,
    val label: Color,
    val secondary: Color,
    val glyph: Color,
    val accent: Color,
    val barTint: Color,
    val barSaturation: Float,
    val barRim: Float,
    val pill: Color,
    val shadowScale: Float,
)

val DarkPal = Pal(
    dark = true,
    page = Color.Black,
    grouped = Color.Black,
    cell = Color(0xFF1C1C1E),
    label = Color.White,
    secondary = Color(0x99EBEBF5),
    glyph = Color(0xFFEBEBEB),
    accent = Color(0xFF4796E5),
    barTint = Color(0xFF515156).copy(alpha = .52f),
    barSaturation = 1.5f,
    barRim = .35f,
    pill = Color(0xFF1C1C1E).copy(alpha = .96f),
    shadowScale = 1f,
)

val LightPal = Pal(
    dark = false,
    page = Color.White,
    grouped = Color(0xFFF2F2F7),
    cell = Color.White,
    label = Color.Black,
    secondary = Color(0x993C3C43),
    glyph = Color(0xFF1C1C1E),
    accent = Color(0xFF0088FF),
    barTint = Color(0xFFF7F7F9).copy(alpha = .78f),
    barSaturation = 1.6f,
    barRim = .9f,
    pill = Color.Black.copy(alpha = .075f),
    shadowScale = .6f,
)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)
val InterDisplay = FontFamily(Font(R.font.inter_display_bold, FontWeight.Bold))

object Type {
    val tab = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.01.em)
    val largeTitle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 41.sp, letterSpacing = (-0.02).em)
    val title2 = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.02).em)
    val headline = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp)
    val small = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 15.sp)
}

/** The few labels, in Hebrew or English (the bar flips right-to-left with Hebrew). */
class Words(val he: Boolean) {
    val library = if (he) "ספריה" else "Library"
    val collections = if (he) "אוספים" else "Collections"
    val memories = if (he) "זיכרונות" else "Memories"
    val pinned = if (he) "מוצמדים" else "Pinned"
    val favourites = if (he) "מועדפים" else "Favourites"
    val recentlySaved = if (he) "נשמרו לאחרונה" else "Recently Saved"
    val map = if (he) "מפה" else "Map"
    val albums = if (he) "אלבומים" else "Albums"
    val people = if (he) "אנשים וחיות מחמד" else "People & Pets"
    val trips = if (he) "טיולים" else "Trips"
    val noMemories = if (he) "אין זיכרונות זמינים" else "No Memories Available"
    val allowPhotos = if (he) "הצג את התמונות שלי מאחורי הזכוכית" else "Show my photos behind the glass"
}

/** SF-Symbols look-alikes (the same drawings as in Photos). */
object Sym {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0Z"

    private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r},${y}h${w - 2 * r}a$r,$r 0 0 1 $r,$r" + "v${h - 2 * r}a$r,$r 0 0 1 ${-r},$r" +
            "h${-(w - 2 * r)}a$r,$r 0 0 1 ${-r},${-r}" + "v${-(h - 2 * r)}a$r,$r 0 0 1 $r,${-r}Z"

    private fun build(name: String, vw: Float = 24f, mirror: Boolean = false, block: ImageVector.Builder.() -> Unit) =
        ImageVector.Builder(name, vw.dp, 24.dp, vw, 24f, autoMirror = mirror).apply(block).build()

    private fun ImageVector.Builder.s(d: String, w: Float = 2f) = addPath(
        pathData = addPathNodes(d), fill = null, stroke = SolidColor(Color.Black),
        strokeLineWidth = w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )

    private fun ImageVector.Builder.f(d: String, evenOdd: Boolean = false) = addPath(
        pathData = addPathNodes(d), fill = SolidColor(Color.Black),
        pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
    )

    // Mirrored in Hebrew, as on iPhone (the back frame moves to the top left).
    val library = build("library", 26f, mirror = true) {
        s("M7.6 6.3V5.4A2.4 2.4 0 0 1 10 3h10.6a2.9 2.9 0 0 1 2.9 2.9v8.4a2.3 2.3 0 0 1-2.3 2.3", 1.9f)
        f("M5.1 7.6h12.6a2.8 2.8 0 0 1 2.8 2.8v8.3a2.8 2.8 0 0 1-2.8 2.8H5.1a2.8 2.8 0 0 1-2.8-2.8v-8.3a2.8 2.8 0 0 1 2.8-2.8zm9.5 3a1.65 1.65 0 1 0 0 3.3 1.65 1.65 0 0 0 0-3.3zM4.3 19.4h14.3l-3.5-3.9a.9.9 0 0 0-1.33 0l-1.5 1.6-3.1-3.45a.9.9 0 0 0-1.33 0z", evenOdd = true)
    }
    val collections = build("collections") {
        f(rrect(2.6f, 9.2f, 18.8f, 12.6f, 3f)); f(rrect(4.8f, 5.6f, 14.4f, 2.3f, 1.15f)); f(rrect(7.2f, 2.4f, 9.6f, 2f, 1f))
    }
    val search = build("search") { s(circle(10.4f, 10.4f, 6.6f), 2.3f); s("M15.4 15.4l5.2 5.2", 2.6f) }
    val sliders = build("sliders") {
        s("M3.5 6.5h5.5M13 6.5h7.5M3.5 12h10.5M18 12h2.5M3.5 17.5h3.5M11 17.5h9.5", 1.9f)
        s(circle(11f, 6.5f, 2f), 1.9f); s(circle(16f, 12f, 2f), 1.9f); s(circle(9f, 17.5f, 2f), 1.9f)
    }
    val heartFill = build("heartFill") {
        f("M12 20.3s-7.9-4.7-7.9-10.4A4.4 4.4 0 0 1 8.5 5.5c1.5 0 2.8.8 3.5 2 .7-1.2 2-2 3.5-2a4.4 4.4 0 0 1 4.4 4.4c0 5.7-7.9 10.4-7.9 10.4z")
    }
    val chevronDown = build("chevronDown") { s("M4.8 8.6l7.2 7.2 7.2-7.2", 2.8f) }
}
