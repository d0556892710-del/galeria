package com.galeria.lenslab

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * What the phone really renders, frame by frame (Android's FrameMetrics, not a guess): frames in
 * the last second, average and worst frame time, GPU time, and frames that missed their deadline.
 */
class FrameStats(private val activity: Activity) {
    private val lock = Any()
    private var n = 0
    private var jank = 0
    private var sum = 0L
    private var worst = 0L
    private var gpu = 0L
    private var thread: HandlerThread? = null
    val text = mutableStateOf("")

    private val listener = Window.OnFrameMetricsAvailableListener { _, m, _ ->
        val total = m.getMetric(FrameMetrics.TOTAL_DURATION)
        val deadline = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE) else 16_666_667L
        val g = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.GPU_DURATION) else 0L
        synchronized(lock) {
            n++; sum += total; gpu += g
            if (total > worst) worst = total
            if (total > deadline) jank++
        }
    }

    fun start() {
        if (thread != null) return
        val t = HandlerThread("frame-stats").also { it.start() }
        thread = t
        activity.window.addOnFrameMetricsAvailableListener(listener, Handler(t.looper))
    }

    fun stop() {
        val t = thread ?: return
        runCatching { activity.window.removeOnFrameMetricsAvailableListener(listener) }
        t.quitSafely(); thread = null
    }

    suspend fun run() {
        while (true) {
            delay(1000)
            val hz = activity.display?.refreshRate ?: 60f
            val s = synchronized(lock) {
                val r = if (n <= 2) String.format(Locale.US, "%.0f Hz · idle", hz)
                else String.format(
                    Locale.US, "%.0f Hz · %d fps · avg %.1f ms · max %.1f ms · gpu %.1f ms · late %d",
                    hz, n, sum / n / 1e6, worst / 1e6, gpu / n / 1e6, jank,
                )
                n = 0; jank = 0; sum = 0; worst = 0; gpu = 0
                r
            }
            text.value = s
        }
    }
}

/** Ask for the display's fastest mode (120 Hz on the POCO) while the lab is open. */
fun applyRefresh(a: Activity, fast: Boolean) {
    val d = a.display ?: return
    val cur = d.mode
    val best = d.supportedModes
        .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
        .maxByOrNull { it.refreshRate }
    val attrs = a.window.attributes
    attrs.preferredDisplayModeId = if (fast && best != null) best.modeId else 0
    a.window.attributes = attrs
}

private fun prop(name: String): String = try {
    val p = Runtime.getRuntime().exec(arrayOf("getprop", name))
    p.inputStream.bufferedReader().readText().trim()
} catch (t: Throwable) {
    ""
}

/** The facts that decide how the glass can be drawn on this phone. */
fun diagnostics(a: Activity): String {
    val lines = ArrayList<String>()
    lines += "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT} · ${Build.MANUFACTURER} ${Build.MODEL}"
    if (Build.VERSION.SDK_INT >= 31) lines += "Chip: ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}"
    val os = listOf("ro.mi.os.version.name", "ro.mi.os.version.incremental", "ro.miui.ui.version.name")
        .map { prop(it) }.filter { it.isNotEmpty() }
    if (os.isNotEmpty()) lines += "HyperOS / MIUI: ${os.joinToString(" ")}"
    val r = prop("debug.hwui.renderer")
    val vk = prop("ro.hwui.use_vulkan")
    lines += "UI renderer: ${r.ifEmpty { "default" }}${if (vk.isNotEmpty()) " (use_vulkan=$vk)" else ""}  — skiavk = Vulkan, skiagl = OpenGL"
    lines += "AGSL RuntimeShader: ${Fx.agslError?.let { "OFF — $it" } ?: "on"}"
    lines += "RenderEffect blur: ${if (Fx.blur) "on" else "off"}"
    if (Build.VERSION.SDK_INT >= 31) {
        val wm = a.getSystemService(WindowManager::class.java)
        lines += "System window blur: ${if (wm.isCrossWindowBlurEnabled) "on" else "off (battery saver / HyperOS setting)"} — not used here"
    }
    a.display?.let { d ->
        val modes = d.supportedModes.map { it.refreshRate.toInt() }.distinct().sorted()
        lines += "Display: ${d.refreshRate.toInt()} Hz now · modes $modes"
    }
    return lines.joinToString("\n")
}

/** The tuning panel: every lens value live, with diagnostics and a copy button. */
@Composable
fun LabPanel(cfg: LabConfig, pal: Pal, activity: Activity, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val diag by produceState("…") { value = withContext(Dispatchers.IO) { diagnostics(activity) } }
    val scheme = if (pal.dark) darkColorScheme() else lightColorScheme()
    val small = Type.small.copy(color = pal.label)
    MaterialTheme(colorScheme = scheme) {
        Box(
            Modifier
                .statusBarsPadding()
                .padding(10.dp)
                .fillMaxWidth()
                .heightIn(max = 470.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(pal.cell.copy(alpha = .97f))
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Lens Lab", Modifier.weight(1f), style = Type.headline.copy(color = pal.label))
                    BasicText("Close", Modifier.clickable(onClick = onClose).padding(8.dp), style = Type.body.copy(color = pal.accent))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Frame stats", Modifier.weight(1f), style = Type.body.copy(color = pal.label))
                    Switch(cfg.showStats, { cfg.showStats = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Fastest refresh (120 Hz)", Modifier.weight(1f), style = Type.body.copy(color = pal.label))
                    Switch(cfg.force120, { cfg.force120 = it; applyRefresh(activity, it) })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicText("Speed", Modifier.weight(1f), style = Type.body.copy(color = pal.label))
                    listOf(1f to "1×", .25f to "¼×", .05f to "1/20×").forEach { (v, t) ->
                        val on = cfg.timeScale == v
                        BasicText(
                            t,
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (on) pal.accent else pal.secondary.copy(alpha = .18f))
                                .clickable { cfg.timeScale = v }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            style = Type.body.copy(color = if (on) androidx.compose.ui.graphics.Color.White else pal.label),
                        )
                    }
                }
                cfg.knobs.forEach { k ->
                    Row(Modifier.padding(top = 6.dp)) {
                        BasicText(k.label, Modifier.weight(1f), style = small)
                        BasicText(k.text(), style = small)
                    }
                    Slider(value = k.value, onValueChange = { k.value = it }, valueRange = k.min..k.max, modifier = Modifier.heightIn(max = 30.dp))
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicText(
                        "Reset", Modifier.clip(RoundedCornerShape(50)).background(pal.secondary.copy(alpha = .18f)).clickable { cfg.reset() }
                            .padding(horizontal = 14.dp, vertical = 8.dp), style = Type.body.copy(color = pal.label),
                    )
                    BasicText(
                        "Copy values", Modifier.clip(RoundedCornerShape(50)).background(pal.accent).clickable {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Lens Lab", cfg.summary() + "\n" + diag))
                        }.padding(horizontal = 14.dp, vertical = 8.dp), style = Type.body.copy(color = androidx.compose.ui.graphics.Color.White),
                    )
                }
                BasicText(diag, Modifier.padding(top = 12.dp), style = small.copy(color = pal.secondary))
            }
        }
    }
    LaunchedEffect(cfg) {
        snapshotFlow { cfg.summary() + cfg.showStats + cfg.force120 }.collectLatest { delay(400); cfg.save(ctx) }
    }
}

/** The small round button that opens the panel. */
@Composable
fun LabButton(pal: Pal, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(pal.cell.copy(alpha = .85f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(rememberVectorPainter(Sym.sliders), "Lens Lab", Modifier.size(20.dp), colorFilter = ColorFilter.tint(pal.label))
    }
}
