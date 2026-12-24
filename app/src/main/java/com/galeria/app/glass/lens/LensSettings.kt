package com.galeria.app.glass.lens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The colours and text styles of the host app's settings pages. */
data class LensPagePalette(
    val dark: Boolean,
    val cell: Color,
    val label: Color,
    val secondary: Color,
    val accent: Color,
    val separator: Color,
    val track: Color,
    val switchOn: Color,
    val switchOff: Color,
    val body: TextStyle = TextStyle(fontSize = 17.sp),
    val header: TextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    val footnote: TextStyle = TextStyle(fontSize = 13.sp),
    /** The page's background, behind the pinned previews. */
    val page: Color = Color.Black,
    val title: TextStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
)

/**
 * The lens values in three groups, each under its own live preview that stays pinned at the top
 * while its values scroll beneath it:
 *  1. Glass everywhere — [generalPreview]: the bar and buttons at rest.
 *  2. Motion and stretch — [motionPreview]: the lens travelling between tabs by itself.
 *  3. The bubble — [bubblePreview]: the lens held lifted, to see every optical value at once.
 * Every value has a ⓘ that unfolds what it does, what it enlarges and why. Changes show at once
 * (the config is live); [onSave] stores [LensConfig.encode]. Use inside a LazyColumn.
 */
@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.lensSettingsItems(
    cfg: LensConfig,
    pal: LensPagePalette,
    hebrew: Boolean,
    onSave: () -> Unit,
    generalPreview: @Composable () -> Unit,
    motionPreview: @Composable () -> Unit,
    bubblePreview: @Composable () -> Unit,
) {
    fun t(he: String, en: String) = if (hebrew) he else en

    // ---- 1. Glass everywhere ----
    stickyHeader(key = "pv-general") {
        PinnedPreview(t("הזכוכית בכל הגלריה", "Glass everywhere"), pal, generalPreview)
    }
    item(key = "general") {
        Column {
            Group(pal) {
                SwitchRow(
                    t("זכוכית עבה בכפתורים ובסרגלים", "Thick glass on buttons and bars"),
                    t(
                        "אותה אופטיקה של העדשה, על כל משטח זכוכית בגלריה: הכפתורים, הסרגלים, החיפוש וחץ הגלילה. השוליים משבירים את מה שמאחור, וקשת עדינה וברק מופיעים בקצוות. כבוי = זכוכית רגילה (טשטוש וגוון בלבד).",
                        "The lens optics on every glass surface: buttons, bars, search, the scroll arrows. Off = plain glass (blur and tint only).",
                    ),
                    cfg.surfaceOn, hebrew, pal,
                ) { cfg.surfaceOn = it; onSave() }
                cfg.surfaceKnobs.forEach { k -> Divider(pal); KnobRow(k, hebrew, pal, onSave) }
            }
            Footer(t("סוג הזכוכית (שקוף, כהה, חלבי) ועוצמת השקיפות נבחרים בדף ההגדרות הראשי. בזכוכית שקופה השוליים חזקים יותר, בחלבית עדינים יותר.", "The kind of glass (Clear, Tinted, Frosted) and its transparency are chosen on the main Settings page."), pal)
            Spacer(Modifier.height(18.dp))
        }
    }

    // ---- 2. Motion and stretch ----
    stickyHeader(key = "pv-motion") {
        PinnedPreview(t("תנועה ומתיחה", "Motion and stretch"), pal, motionPreview)
    }
    item(key = "motion") {
        Column {
            Group(pal) {
                KnobRow(cfg.stretch, hebrew, pal, onSave)
                cfg.motionKnobs.forEach { k -> Divider(pal); KnobRow(k, hebrew, pal, onSave) }
                Divider(pal)
                SpeedRow(cfg, hebrew, pal)
            }
            Footer(t("בתצוגה למעלה העדשה עוברת בין הכרטיסיות לבד, כדי לראות את המעבר והמתיחה תוך כדי שינוי. אפשר גם לגעת ולגרור.", "Above, the lens travels between the tabs by itself, so the move and the stretch show as you change them. You can also touch and drag."), pal)
            Spacer(Modifier.height(18.dp))
        }
    }

    // ---- 3. The bubble ----
    stickyHeader(key = "pv-bubble") {
        PinnedPreview(t("הבועה", "The bubble"), pal, bubblePreview)
    }
    item(key = "bubble") {
        Column {
            Group(pal) {
                SwitchRow(
                    t("עדשת זכוכית בסרגלים", "Glass lens in bars"),
                    t(
                        "כשנוגעים בסרגל (ספרייה / אוספים, שנים / חודשים / הכל), הבחירה מתרוממת לעדשת זכוכית שזזה עם האצבע, מגדילה ומשבירה את מה שמתחתיה, כמו ב-iOS 26. כבוי = הבחירה רק מחליקה, בלי עדשה.",
                        "Touching a bar (Library / Collections, Years / Months / All) lifts the selection into a glass lens that follows your finger, as in iOS 26. Off = the selection only slides.",
                    ),
                    cfg.enabled, hebrew, pal,
                ) { cfg.enabled = it; onSave() }
                Divider(pal)
                RestRow(cfg, hebrew, pal, onSave)
                (cfg.lensKnobs + listOf(cfg.liftW, cfg.liftH, cfg.round)).forEach { k -> Divider(pal); KnobRow(k, hebrew, pal, onSave) }
            }
            Footer(t("בתצוגה למעלה הבועה מוחזקת מורמת, כך שכל שינוי (הגדלה, שבירה, קשת, ברק, צל, צורה) נראה מיד.", "Above, the bubble is held lifted, so every change (magnification, bending, rainbow, shine, shadow, shape) shows at once."), pal)
            Spacer(Modifier.height(22.dp))
            Group(pal) { ResetRow(cfg, hebrew, pal, onSave) }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** A section's title and its live preview, pinned at the top while the section scrolls. */
@Composable
private fun PinnedPreview(title: String, pal: LensPagePalette, preview: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(pal.page).padding(bottom = 10.dp)) {
        BasicText(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp), style = pal.title.copy(color = pal.label))
        preview()
    }
}

/** The resting selection: clear glass, or the dark pill. */
@Composable
private fun RestRow(cfg: LensConfig, hebrew: Boolean, pal: LensPagePalette, onSave: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(if (hebrew) "הבחירה במנוחה" else "Selection at rest", Modifier.weight(1f), style = pal.body.copy(color = pal.label))
            listOf(true to (if (hebrew) "שקוף" else "Clear"), false to (if (hebrew) "כהה" else "Dark")).forEach { (v, label) ->
                val on = cfg.restClear == v
                BasicText(
                    label,
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) pal.accent else pal.track)
                        .clickable { cfg.restClear = v; onSave() }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    style = pal.footnote.copy(color = if (on) Color.White else pal.label, fontWeight = FontWeight.SemiBold),
                )
            }
            InfoButton(open, hebrew, pal) { open = !open }
        }
        Help(
            open,
            if (hebrew) "איך נראית הבחירה כשלא נוגעים בסרגל. שקוף = זכוכית שקופה עם שוליים וברק, ורואים דרכה את מה שמאחור (כמו באייפון מעל תמונות צבעוניות). כהה = גלולה כהה מלאה, שבולטת יותר על רקע שחור."
            else "How the selection looks when the bar is not touched. Clear = see-through glass with a rim and shine (as on iPhone over colourful photos). Dark = a solid dark pill.",
            pal,
        )
    }
}

@Composable
private fun Header(text: String, pal: LensPagePalette) {
    BasicText(text, Modifier.padding(start = 36.dp, end = 36.dp, top = 22.dp, bottom = 8.dp), style = pal.header.copy(color = pal.label))
}

@Composable
private fun Footer(text: String, pal: LensPagePalette) {
    BasicText(text, Modifier.padding(start = 36.dp, end = 36.dp, top = 8.dp), style = pal.footnote.copy(color = pal.secondary))
}

@Composable
private fun Group(pal: LensPagePalette, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(pal.cell),
        content = content,
    )
}

@Composable
private fun Divider(pal: LensPagePalette) {
    Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(pal.separator))
}

/** The ⓘ button: a small ringed "i" that turns solid while its explanation is open. */
@Composable
private fun InfoButton(open: Boolean, hebrew: Boolean, pal: LensPagePalette, onClick: () -> Unit) {
    val desc = if (hebrew) "מה זה עושה?" else "What does this do?"
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .then(if (open) Modifier.background(pal.accent, CircleShape) else Modifier.border(1.5.dp, pal.accent, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            BasicText("i", style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (open) Color.White else pal.accent))
        }
    }
}

@Composable
private fun Help(open: Boolean, text: String, pal: LensPagePalette) {
    AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        BasicText(
            text,
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            style = pal.footnote.copy(color = pal.secondary, lineHeight = 19.sp),
        )
    }
}

@Composable
private fun KnobRow(k: LensKnob, hebrew: Boolean, pal: LensPagePalette, onSave: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(k.label(hebrew), Modifier.weight(1f), style = pal.body.copy(color = pal.label))
            BasicText(k.text(), style = pal.body.copy(color = pal.secondary))
            InfoButton(open, hebrew, pal) { open = !open }
        }
        Help(open, k.help(hebrew), pal)
        Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
            LensSlider(k, pal, onSave)
        }
    }
}

@Composable
private fun SwitchRow(title: String, help: String, on: Boolean, hebrew: Boolean, pal: LensPagePalette, onChange: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(title, Modifier.weight(1f), style = pal.body.copy(color = pal.label))
            Box(
                Modifier
                    .toggleable(value = on, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Switch, onValueChange = onChange)
                    .padding(horizontal = 4.dp)
            ) { Switch(on, pal) }
            InfoButton(open, hebrew, pal) { open = !open }
        }
        Help(open, help, pal)
    }
}

/** UISwitch in iOS 26 proportions: a 64 × 28 capsule with a pill knob. */
@Composable
private fun Switch(on: Boolean, pal: LensPagePalette) {
    val track by animateColorAsState(if (on) pal.switchOn else pal.switchOff, label = "track")
    val x by animateDpAsState(if (on) 24.dp else 2.dp, spring(dampingRatio = .68f, stiffness = 520f), label = "knob")
    Box(Modifier.size(width = 64.dp, height = 28.dp).background(track, RoundedCornerShape(14.dp)), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .offset(x = x)
                .size(width = 38.dp, height = 24.dp)
                .shadow(2.dp, RoundedCornerShape(12.dp))
                .background(Color.White, RoundedCornerShape(12.dp))
        )
    }
}

/** Slow motion, to watch a move frame by frame. Not saved. */
@Composable
private fun SpeedRow(cfg: LensConfig, hebrew: Boolean, pal: LensPagePalette) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(if (hebrew) "הילוך איטי" else "Slow motion", Modifier.weight(1f), style = pal.body.copy(color = pal.label))
            listOf(1f to (if (hebrew) "רגיל" else "1×"), .25f to "¼", .05f to "1/20").forEach { (v, label) ->
                val on = cfg.timeScale == v
                BasicText(
                    label,
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (on) pal.accent else pal.track)
                        .clickable { cfg.timeScale = v }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    style = pal.footnote.copy(color = if (on) Color.White else pal.label, fontWeight = FontWeight.SemiBold),
                )
            }
            InfoButton(open, hebrew, pal) { open = !open }
        }
        Help(
            open,
            if (hebrew) "מאט את כל התנועה של העדשה (פי 4 או פי 20) כדי לראות כל שלב: ההרמה, המתיחה, הקשת והנחיתה. לא נשמר: כשיוצאים מהדף זה חוזר למהירות רגילה."
            else "Slows every lens move (4× or 20×) to see each step. Not saved: back to normal when you leave this page.",
            pal,
        )
    }
    // Leaving the page always returns to real time.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { cfg.timeScale = 1f } }
}

@Composable
private fun ResetRow(cfg: LensConfig, hebrew: Boolean, pal: LensPagePalette, onSave: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) { if (armed) { delay(3000); armed = false } }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable {
                if (armed) { cfg.reset(); onSave(); armed = false } else armed = true
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            if (armed) (if (hebrew) "הקש שוב לאישור" else "Tap again to confirm")
            else (if (hebrew) "איפוס לערכי האייפון" else "Reset to the iPhone values"),
            style = pal.body.copy(color = Color(0xFFFF453A)),
        )
    }
}

/**
 * iOS-style slider over a knob's range, right-to-left aware, with a tick at the iPhone value.
 * As on iPhone, only a sideways drag moves it (by how far the finger moves, without jumping to the
 * finger); an up-or-down drag scrolls the page, and a tap changes nothing.
 */
@Composable
private fun LensSlider(k: LensKnob, pal: LensPagePalette, onSave: () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptic = LocalHapticFeedback.current
    val save by rememberUpdatedState(onSave)
    val span = (k.max - k.min).coerceAtLeast(1e-6f)
    val f = ((k.value - k.min) / span).coerceIn(0f, 1f)
    val defF = ((k.def - k.min) / span).coerceIn(0f, 1f)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .semantics { stateDescription = k.text() }
            .pointerInput(k, rtl) {
                fun move(dx: Float) {
                    val before = k.value
                    val after = (before + (if (rtl) -dx else dx) / size.width * span).coerceIn(k.min, k.max)
                    if ((before - k.def) * (after - k.def) < 0f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    k.value = after
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var over = 0f
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, o -> change.consume(); over = o }
                    if (drag != null) {
                        move(over)
                        horizontalDrag(drag.id) { change -> move(change.positionChange().x); change.consume() }
                        save()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val w = maxWidth
        Box(Modifier.fillMaxWidth().height(4.dp).background(pal.track, RoundedCornerShape(2.dp)))
        Box(Modifier.width(w * f).height(4.dp).background(pal.accent, RoundedCornerShape(2.dp)))
        // A small mark at the iPhone value.
        Box(Modifier.offset(x = (w - 2.dp) * defF).size(width = 2.dp, height = 10.dp).background(pal.secondary.copy(alpha = .6f), RoundedCornerShape(1.dp)))
        Box(
            Modifier
                .offset(x = (w - 28.dp) * f)
                .size(28.dp)
                .shadow(3.dp, CircleShape)
                .background(Color.White, CircleShape)
        )
    }
}
