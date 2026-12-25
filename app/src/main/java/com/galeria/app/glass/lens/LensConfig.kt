package com.galeria.app.glass.lens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** One adjustable value of the lens: range, default, and what it does (Hebrew and English). */
@Stable
class LensKnob(
    val key: String,
    val he: String,
    val en: String,
    val helpHe: String,
    val helpEn: String,
    val min: Float,
    val max: Float,
    val def: Float,
    val decimals: Int = 2,
) {
    var value by mutableFloatStateOf(def)
    fun text(): String = String.format(Locale.US, "%.${decimals}f", value)
    fun label(hebrew: Boolean) = if (hebrew) he else en
    fun help(hebrew: Boolean) = if (hebrew) helpHe else helpEn
}

/**
 * Every number that shapes the lens. Defaults are the values tuned in Lens Lab against the
 * iPhone screenshots (lifted lens 1.17 × tab, 1.14 × bar, ×1.2 magnification).
 * Saved as one short text ([encode] / [decode]) in whatever store the app uses.
 */
@Stable
class LensConfig {
    /** Off = the selection only slides, without lifting into a lens. */
    var enabled by mutableStateOf(true)

    /** The resting selection: true = clear glass (like iPhone over colour), false = a dark pill. */
    var restClear by mutableStateOf(false)

    val zoom = LensKnob(
        "zoom", "הגדלה", "Magnification",
        "כמה העדשה מגדילה את מה שמתחתיה (האייקון והכיתוב) כשהיא מורמת, כמו זכוכית מגדלת. 1.00 = בלי הגדלה. באייפון בערך 1.20. גבוה יותר = האייקון נראה גדול יותר בתוך הזכוכית.",
        "How much the lifted lens enlarges what is under it (icon and label), like a magnifying glass. 1.00 = none. About 1.20 on iPhone.",
        1f, 1.6f, 1.2f,
    )
    val refraction = LensKnob(
        "refr", "שבירת אור בשוליים", "Rim refraction",
        "כמה רחוק מחוץ לעדשה השוליים \"שואבים\" תוכן ומקפלים אותו פנימה, כמו קצה עבה של זכוכית אמיתית. גבוה יותר = שוליים מעוותים וחזקים יותר, תחושה של זכוכית עבה. 0 = שוליים שטוחים, בלי עובי. (ביחידות dp)",
        "How far outside the lens the rim pulls content in and folds it, like the thick edge of real glass. Higher = stronger, thicker-looking rim. 0 = flat. (dp)",
        0f, 40f, 22f, 1,
    )
    val band = LensKnob(
        "band", "רוחב השוליים", "Bevel width",
        "כמה רחבה הרצועה ליד הקצה שבה האור נשבר. צר = קצה דק וחד כמו באייפון, והמרכז נשאר נקי. רחב = העיוות נכנס עמוק יותר לתוך העדשה.",
        "How wide the band along the edge is where light bends. Narrow = a thin, sharp rim like iPhone with a clean centre. Wide = the bending reaches deeper inside.",
        .15f, 1f, .42f,
    )
    val dispersion = LensKnob(
        "disp", "קשת צבעים", "Rainbow",
        "פירוק האור לצבעי הקשת בשולי העדשה, כמו פריזמה. מופיע בעיקר על קצוות של טקסט ותמונות, ומתחזק בזמן תנועה. 0 = בלי צבעים. גבוה = קשת חזקה ורחבה.",
        "Splits light into rainbow colours at the rim, like a prism. Shows mostly on edges of text and photos, stronger while moving. 0 = none.",
        0f, 1f, .5f,
    )
    val highlight = LensKnob(
        "spec", "השתקפויות אור", "Highlights",
        "הברק הלבן על שולי הזכוכית. כיוון האור מסתובב כשהעדשה זזה לאורך הסרגל, כך שהזכוכית מרגישה אמיתית ולא מודבקת. 0 = בלי ברק.",
        "The white shine on the glass rim. Its direction turns as the lens travels along the bar, so the glass feels real. 0 = none.",
        0f, 1.6f, 1f,
    )
    val shadow = LensKnob(
        "shadow", "צל", "Shadow",
        "הצל הרך מתחת לעדשה כשהיא מורמת. נותן תחושה של עומק, שהזכוכית מרחפת מעל הסרגל. 0 = בלי צל.",
        "The soft shadow under the lifted lens: depth, as if the glass floats above the bar. 0 = none.",
        0f, .5f, .16f,
    )
    val liftW = LensKnob(
        "liftW", "רוחב בהרמה", "Lifted width",
        "רוחב העדשה המורמת ביחס לכרטיסייה אחת. באייפון 1.17, כלומר קצת יותר רחבה מהכרטיסייה.",
        "Width of the lifted lens compared with one tab. 1.17 on iPhone (a little wider than the tab).",
        1f, 1.45f, 1.17f,
    )
    val liftH = LensKnob(
        "liftH", "גובה בהרמה", "Lifted height",
        "גובה העדשה המורמת ביחס לגובה הסרגל. באייפון 1.14, כלומר היא בולטת מעט מעל ומתחת לסרגל.",
        "Height of the lifted lens compared with the bar. 1.14 on iPhone: it sticks out a little above and below.",
        1f, 1.45f, 1.14f,
    )
    val round = LensKnob(
        "round", "עיגול", "Roundness",
        "צורת העדשה המורמת. 0 = קפסולה (צדדים ישרים וקצוות חצי עיגול). 1 = אליפסה מלאה. באייפון קרוב לקפסולה, ובזמן תנועה היא נעשית עגולה יותר מעצמה.",
        "Shape of the lifted lens: 0 = capsule, 1 = full ellipse. Close to a capsule on iPhone; it rounds out by itself while moving.",
        0f, 1f, .3f,
    )
    val stretch = LensKnob(
        "stretch", "מתיחה בתנועה", "Stretch while moving",
        "כמה העדשה נמתחת לאורך ומשתטחת כשהיא נעה מהר, וחוזרת לצורתה בגמישות כשהיא נעצרת. 0 = בלי מתיחה, גבוה = כמו טיפה גמישה.",
        "How much the lens gets longer and flatter when it moves fast, springing back when it stops. 0 = none.",
        0f, 1f, .28f,
    )
    val moveK = LensKnob(
        "moveK", "מהירות המעבר", "Move speed",
        "כמה מהר העדשה עוברת לכרטיסייה שנבחרה (קשיחות הקפיץ). גבוה = מעבר מהיר וחד. נמוך = רך ואיטי.",
        "How fast the lens travels to the chosen tab (spring stiffness). Higher = quicker and snappier.",
        100f, 900f, 330f, 0,
    )
    val moveDamp = LensKnob(
        "moveD", "ריסון המעבר", "Move damping",
        "האם העדשה עוצרת בדיוק ביעד או חולפת אותו מעט וחוזרת. נמוך = \"קפיצה\" מעבר ליעד. 1 = עצירה חלקה בלי חריגה.",
        "Whether the lens stops exactly on target or overshoots a little and comes back. Lower = more overshoot; 1 = no overshoot.",
        .4f, 1.1f, .8f,
    )
    val liftK = LensKnob(
        "liftK", "מהירות ההרמה", "Lift speed",
        "כמה מהר הזכוכית מתרוממת כשנוגעים בסרגל, ונוחתת כשעוזבים.",
        "How fast the glass lifts when you touch the bar, and lands when you let go.",
        150f, 1200f, 520f, 0,
    )
    val liftDamp = LensKnob(
        "liftD", "רטט ג'לי", "Jelly",
        "כמה הזכוכית רוטטת כשהיא נוחתת. נמוך = יותר רטט, כמו ג'לי. גבוה = נחיתה שקטה בלי רטט.",
        "How much the glass wobbles when it lands. Lower = more jelly; higher = a calm landing.",
        .3f, 1f, .6f,
    )

    // ---- The same glass on every other glass surface (buttons, bars, the search circle) ----
    /** Off = plain frosted glass on buttons and bars (blur and tint only). */
    var surfaceOn by mutableStateOf(true)
    val surfRefr = LensKnob(
        "sRefr", "שבירה בשולי הזכוכית", "Edge refraction",
        "כמו באייפון, על כל הכפתורים והסרגלים: השוליים מגדילים את מה שמתחתיהם, כמו קצה של עדשה עבה, וכך הכפתור נראה כמו גוש זכוכית ולא כמו מדבקה שקופה. גבוה יותר = הגדלה חזקה יותר בשוליים. 0 = שוליים שטוחים. (ביחידות dp)",
        "As on iPhone, on every button and bar: the edges magnify what lies under them, like the rim of a thick lens, so a button looks like a piece of glass, not a sticker. 0 = flat. (dp)",
        0f, 20f, 6.5f, 1,
    )
    val surfBand = LensKnob(
        "sBand", "רוחב שולי הזכוכית", "Edge width",
        "כמה רחבה הרצועה בשולי כל כפתור שבה האור נשבר. צר = קצה דק וחד. רחב = העיוות נכנס עמוק יותר לתוך הכפתור.",
        "How wide the bending band along each button's edge is. Narrow = a thin sharp edge; wide = deeper.",
        .15f, 1f, .38f,
    )
    val surfDisp = LensKnob(
        "sDisp", "קשת בשולי הזכוכית", "Edge rainbow",
        "קשת צבעים עדינה בשולי הכפתורים והסרגלים, כשיש מאחוריהם קצוות חדים (טקסט, תמונות). בזכוכית \"חלבית\" היא כמעט לא נראית, כי מה שמאחור מטושטש. 0 = בלי צבעים.",
        "A soft rainbow on the edges of buttons and bars where sharp edges lie behind them. Barely visible on frosted glass. 0 = none.",
        0f, 1f, .15f,
    )
    val surfSpec = LensKnob(
        "sSpec", "ברק על הזכוכית", "Edge highlights",
        "הברק על שולי כל כפתור. הכיוון שלו משתנה לפי המקום של הכפתור במסך ותוך כדי שהוא זז, כמו אור אמיתי שנופל על זכוכית. 0 = בלי ברק (נשאר רק הקו הבהיר הרגיל).",
        "The shine on each button's edge; its direction follows where the button is and how it moves. 0 = none (only the usual light rim).",
        0f, 1.6f, .27f,
    )

    val lensKnobs = listOf(zoom, refraction, band, dispersion, highlight, shadow)
    val surfaceKnobs = listOf(surfRefr, surfBand, surfDisp, surfSpec)
    val shapeKnobs = listOf(liftW, liftH, round, stretch)
    val motionKnobs = listOf(moveK, moveDamp, liftK, liftDamp)
    val knobs = lensKnobs + shapeKnobs + motionKnobs + surfaceKnobs

    /** 1 = real time. Slow motion to watch a move; never saved. */
    var timeScale by mutableFloatStateOf(1f)

    fun reset() {
        knobs.forEach { it.value = it.def }
        enabled = true
        restClear = false
        surfaceOn = true
    }

    fun encode(): String = "v=$VERSION;on=${if (enabled) 1 else 0};rest=${if (restClear) "c" else "d"};surf=${if (surfaceOn) 1 else 0};" +
        knobs.joinToString(";") { "${it.key}=${it.text()}" }

    /** Reads [encode]'s text; anything missing, unknown or from older defaults stays at the default. */
    fun decode(s: String?) {
        reset()
        if (s.isNullOrBlank()) return
        val m = s.split(';').mapNotNull { kv -> kv.split('=').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        if (m["v"]?.toIntOrNull() != VERSION) return
        enabled = m["on"] != "0"
        restClear = m["rest"] != "d"
        surfaceOn = m["surf"] != "0"
        knobs.forEach { k -> m[k.key]?.toFloatOrNull()?.let { k.value = it.coerceIn(k.min, k.max) } }
    }

    companion object {
        // 2: iPhone values measured on the high-resolution recording (older saved values are dropped).
        const val VERSION = 4
    }
}
