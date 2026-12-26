package com.galeria.app.glass

import android.graphics.BlendMode
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.galeria.app.ui.theme.GlassLook
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The "after" glass: everything here was fitted to the iPhone recording (generated from the approved
 * values, glass-approved.json; do not tune by hand).
 *
 *  - Bars and buttons are two layers of what lies behind them: one almost sharp, one blurred
 *    14.5 dp, each through its own tone curve, added together. Their rim pulls inward.
 *  - Panels (menus) are one layer, blurred 14 dp, that does not bend.
 *  - The bubble bends the page outward and the items inward (so an icon melts along its edge), and
 *    splits colours ALONG the edge, not across it.
 *  - Fields over the depth from the edge are sums of a few bells: three float4 exps per pixel.
 * Lengths inside the shaders are pixels of the recording ([UNIT] of them in a dp).
 */

private const val LENS_FIT = """
uniform shader content;   // upper half: the page and the bar under the lens; lower half: the items
uniform float2 size;      // of one half
uniform float2 center;
uniform float2 halfSize;
uniform float unit;       // device pixels in one pixel of the recording
uniform float lift;
uniform float4 pill;      // the resting selection: x*L + y*L*L + z*chroma + w
uniform float4 flat_;     // or a flat tint (light mode), when its alpha is above 0
uniform float4 ink;       // items in one colour (alpha 1), or iPhone's vibrant blue (alpha 0)

// A capsule with iPhone's continuous corners: straight sides, ends of the superellipse |u|^n + |v|^n = 1
// whose length is ra x the half height. x = distance (negative inside), yz = outward normal.
float3 cap(float2 p, float2 hs, float n, float ra) {
    float rx = min(ra * hs.y, hs.x);
    float u = max(max(abs(p.x) - (hs.x - rx), 0.0) / rx, 0.0001);
    float v = max(abs(p.y) / hs.y, 0.001);
    float f = pow(pow(u, n) + pow(v, n), 1.0 / n);
    float2 g = float2(pow(u / f, n - 1.0) / rx, pow(v / f, n - 1.0) / hs.y);
    float gl = length(g);
    return float3((f - 1.0) / gl, (p.x < 0.0 ? -g.x : g.x) / gl, (p.y < 0.0 ? -g.y : g.y) / gl);
}

float3 under(float2 q) {
    return float4(content.eval(clamp(q, float2(0.5), size - float2(0.5)))).rgb;
}
float item(float2 q) {
    return float4(content.eval(clamp(q, float2(0.5), size - float2(0.5)) + float2(0.0, size.y))).a;
}
float lumi(float3 c) { return dot(c, float3(0.2126, 0.7152, 0.0722)); }

// One wavelength: the page bent by one field and split along the edge, the items bent the other way.
float3 one(float k, float2 src, float2 gl, float2 b1, float2 b2) {
    float3 s = under(src + b1 * k);
    float g = item(gl + b2 * k);
    float L = lumi(s);
    float3 rest = float3(0.0, 0.5843, 1.0275) + L * float3(0.53, 0.40, -0.21);
    float3 held = float3(-0.1069, 0.4354, 0.8966) + L * float3(0.7695, 0.7106, 0.0321);
    float3 blue = clamp(mix(rest, held, lift), 0.0, 1.0);
    return mix(s, mix(blue, ink.rgb, ink.a), g);
}

half4 main(float2 xy) {
    float2 p = (xy - center) / unit;
    float2 hs = halfSize / unit;
    float l = clamp(lift, 0.0, 1.0);
    float3 e = cap(p, hs, mix(2.4, 2.1718, l), mix(1.25, 1.0772, l));
    float d = e.x;
    if (d > 6.0) { return half4(0.0); }
    float2 n = e.yz;
    float q = hs.y / 124.0;
    float x = max(-d, 0.0) / pow(q, 0.7849);
    float4 g0 = (float4(x) - float4(-1.5000, 1.5000, 4.5000, 8.0000)) / float4(2.5000, 2.8000, 3.6000, 4.4000); g0 = exp(-g0 * g0);
    float4 g1 = (float4(x) - float4(12.0000, 17.0000, 22.5000, 28.5000)) / float4(5.4000, 6.6000, 7.2000, 7.6000); g1 = exp(-g1 * g1);
    float4 g2 = (float4(x) - float4(35.0000, 43.0000, 53.0000, 66.0000)) / float4(9.0000, 11.0000, 13.0000, 14.0000); g2 = exp(-g2 * g2);
    float a1 = (dot(g0, float4(3.1087, 2.1015, 1.4983, -1.8935)) + dot(g1, float4(-3.7514, -6.9881, -5.3041, -6.1198)) + dot(g2, float4(-4.7863, -1.6147, -4.9119, -2.3599))) * pow(q, 0.3647);
    float s1 = (dot(g0, float4(17.6964, 9.4912, 7.2765, 5.2654)) + dot(g1, float4(6.2959, 7.1845, 6.9776, 6.3080)) + dot(g2, float4(5.7419, 0.2724, 0.0603, 0.0344))) * pow(q, -0.5098);
    float a2 = dot(g0, float4(21.8690, 15.5747, 14.1969, 10.4429)) + dot(g1, float4(8.7010, 7.3836, 3.3936, 2.4369)) + dot(g2, float4(-0.5517, 0.1800, -0.6689, 0.0564));
    float s2 = dot(g0, float4(47.4338, 21.4148, 15.8861, 6.5509)) + dot(g1, float4(3.8314, 2.7464, 1.9028, 2.5540)) + dot(g2, float4(3.6618, 2.5956, -2.5626, 0.3055));
    float sat = dot(g0, float4(-0.6272, 0.0168, 0.1414, -0.0126)) + dot(g1, float4(0.0638, 0.0512, -0.0053, 0.0203)) + dot(g2, float4(0.1154, 0.0185, 0.0349, 0.0370));
    float gain = dot(g0, float4(-0.5305, -0.1082, -0.0463, -0.0170)) + dot(g1, float4(-0.0310, -0.0198, -0.0175, -0.0305)) + dot(g2, float4(-0.0977, -0.0573, -0.0092, -0.0250));
    float add = dot(g0, float4(-0.2408, 0.0856, -0.0064, 0.0052)) + dot(g1, float4(0.0023, 0.0087, 0.0017, 0.0196)) + dot(g2, float4(0.0517, 0.0411, 0.0067, 0.0189));
    float addY = dot(g0, float4(-0.0760, 0.1514, 0.0260, 0.0190)) + dot(g1, float4(0.0068, 0.0034, -0.0045, -0.0076)) + dot(g2, float4(-0.0081, -0.0176, 0.0005, 0.0009));
    float2 src = xy - n * (a1 * l * unit);
    float2 gl = xy - n * (a2 * l * unit);
    float2 b1 = float2(dot(n, float2(0.4702, -1.7345)), dot(n, float2(-0.6328, -0.1712))) * (s1 * l * unit);
    float2 b2 = float2(dot(n, float2(0.3686, -0.9542)), dot(n, float2(-0.9815, 0.1457))) * (s2 * l * unit);
    float3 c = float3(0.0);
    if (max(dot(b1, b1), dot(b2, b2)) > 0.09) {
        c += one(-1.0000, src, gl, b1, b2) * float3(0.0240, 0.0001, 0.0041);
        c += one(-0.8750, src, gl, b1, b2) * float3(0.0469, 0.0003, 0.0020);
        c += one(-0.7500, src, gl, b1, b2) * float3(0.1312, 0.0018, 0.0023);
        c += one(-0.6250, src, gl, b1, b2) * float3(0.0870, 0.0102, 0.0048);
        c += one(-0.5000, src, gl, b1, b2) * float3(0.1135, 0.0370, 0.0119);
        c += one(-0.3750, src, gl, b1, b2) * float3(0.0781, 0.0356, 0.0101);
        c += one(-0.2500, src, gl, b1, b2) * float3(0.0740, 0.0823, 0.0161);
        c += one(-0.1250, src, gl, b1, b2) * float3(0.0816, 0.1241, 0.0708);
        c += one(0.0, src, gl, b1, b2) * float3(0.2558, 0.3697, 0.2412);
        c += one(0.1250, src, gl, b1, b2) * float3(0.0699, 0.1547, 0.1040);
        c += one(0.2500, src, gl, b1, b2) * float3(0.0044, 0.0705, 0.0686);
        c += one(0.3750, src, gl, b1, b2) * float3(0.0099, 0.0549, 0.0861);
        c += one(0.5000, src, gl, b1, b2) * float3(0.0065, 0.0296, 0.1046);
        c += one(0.6250, src, gl, b1, b2) * float3(0.0034, 0.0135, 0.1036);
        c += one(0.7500, src, gl, b1, b2) * float3(0.0041, 0.0050, 0.0870);
        c += one(0.8750, src, gl, b1, b2) * float3(0.0043, 0.0037, 0.0417);
        c += one(1.0000, src, gl, b1, b2) * float3(0.0055, 0.0070, 0.0410);
    } else {
        c = one(0.0, src, gl, float2(0.0), float2(0.0));
    }
    float L = lumi(c);
    float3 held = L + (c - L) * (1.0 + sat);
    held = clamp(held * (1.0 + gain) + add + addY * n.y * n.y, 0.0, 1.0);
    if (l < 0.999) {
        // The resting selection: the bar's glass, darker and a little warmer, with the item over it.
        float3 s = under(xy);
        float Lb = lumi(s);
        float3 r = clamp(pill.x * Lb + pill.y * Lb * Lb + pill.z * (s - Lb) + pill.w, 0.0, 1.0);
        r = mix(r, mix(s, flat_.rgb, flat_.a), step(0.0001, flat_.a));
        float Lp = lumi(r);
        float3 blue = clamp(float3(0.0, 0.5843, 1.0275) + Lp * float3(0.53, 0.40, -0.21), 0.0, 1.0);
        r = mix(r, mix(blue, ink.rgb, ink.a), item(xy));
        held = mix(r, held, l);
    }
    float cover = clamp(0.5 - d * unit, 0.0, 1.0);
    float line = 0.4000 * exp(-((d - 0.2) / 1.25) * ((d - 0.2) / 1.25)) * (0.9 * n.x * n.x + 0.1) * l;
    return half4(float4(held * cover * (1.0 - line), 1.0 - (1.0 - cover) * (1.0 - line)));
}
"""

private const val TONE_FIT = """
uniform shader content;
uniform float4 k;     // L, L*L, chroma, constant
uniform float dip;    // a little darker over the black page, as measured there
half4 main(float2 xy) {
    float3 c = float4(content.eval(xy)).rgb;   // nothing recorded = the black page
    float L = dot(c, float3(0.2126, 0.7152, 0.0722));
    return half4(float4(clamp(k.x * L + k.y * L * L + k.z * (c - L) + k.w - dip * exp(-L * L / 0.0064), 0.0, 1.0), 1.0));
}
"""

private const val SURFACE_FIT = """
uniform shader content;   // the backdrop, already blurred and toned
uniform float2 center;
uniform float2 halfSize;
uniform float unit;
uniform float circ;       // 1 = a round button, 0 = a bar
uniform float menu;       // 1 = a large panel: no bending, its own rim
uniform float radius;     // of a panel's corners

// A capsule with iPhone's continuous corners: straight sides, ends of the superellipse |u|^n + |v|^n = 1
// whose length is ra x the half height. x = distance (negative inside), yz = outward normal.
float3 cap(float2 p, float2 hs, float n, float ra) {
    float rx = min(ra * hs.y, hs.x);
    float u = max(max(abs(p.x) - (hs.x - rx), 0.0) / rx, 0.0001);
    float v = max(abs(p.y) / hs.y, 0.001);
    float f = pow(pow(u, n) + pow(v, n), 1.0 / n);
    float2 g = float2(pow(u / f, n - 1.0) / rx, pow(v / f, n - 1.0) / hs.y);
    float gl = length(g);
    return float3((f - 1.0) / gl, (p.x < 0.0 ? -g.x : g.x) / gl, (p.y < 0.0 ? -g.y : g.y) / gl);
}

float3 panel(float2 p, float2 hs, float r) {
    float2 q = abs(p) - (hs - float2(r));
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) { float k = max(length(q), 0.0001); return float3(k - r, q / k * s); }
    return q.x > q.y ? float3(q.x - r, s.x, 0.0) : float3(q.y - r, 0.0, s.y);
}
float bell(float x, float w) { return exp(-(x / w) * (x / w)); }

half4 main(float2 xy) {
    float2 p = (xy - center) / unit;
    float2 hs = halfSize / unit;
    float3 e = menu > 0.5 ? panel(p, hs, radius / unit) : cap(p, hs, mix(2.4, 2.0, circ), mix(1.25, 1.0, circ));
    float d = e.x;
    if (d > 6.0) { return half4(0.0); }
    float2 n = e.yz;
    float2 src = xy;
    if (menu < 0.5) {
        float3 m = cap(p, hs, mix(1.5424, 2.0, circ), mix(0.7722, 1.0, circ));
        float x = max(-d, 0.0) / hs.y;
    float4 g0 = (float4(x) - float4(-0.0200, 0.0900, 0.2000, 0.3300)) / float4(0.0800, 0.1000, 0.1200, 0.1400); g0 = exp(-g0 * g0);
    float4 g1 = (float4(x) - float4(0.4800, 0.6500, 0.8200, 1.0000)) / float4(0.1600, 0.1800, 0.1800, 0.1800); g1 = exp(-g1 * g1);
        float bar = (dot(g0, float4(7.6479, 13.5696, 9.2473, 1.3154)) + dot(g1, float4(-0.7013, 0.2241, -0.3336, 0.4974))) * pow(hs.y / 100.0, 0.2791);
        float round_ = 0.338 * hs.y * pow(max(1.0 - x / 0.6, 0.0), 1.5);
        src = center + p / (1.0 + 0.06 * circ) * unit - m.yz * (mix(bar, round_, circ) * unit);
    }
    float3 c = float4(content.eval(src)).rgb;
    float ay = n.y * n.y;
    float ax = n.x * n.x;
    float L = dot(c, float3(0.2126, 0.7152, 0.0722)) / 0.45;
    float light = menu > 0.5
        ? 0.13 * bell(d + 2.5, 1.4) * (0.55 + 0.45 * abs(n.y))
        : 0.42 * clamp(L * L, 0.2, 1.0) * bell(d + 0.9, 1.5) * (ay + 0.12 * ax) + 0.05 * bell(d + 3.0, 2.5) * (ay + 0.6 * ax);
    c = mix(c, float3(1.0), clamp(light, 0.0, 1.0));
    float line = menu > 0.5 ? 0.30 * bell(d - 0.8, 1.1) : 0.42 * bell(d - 0.2, 1.25) * ax;
    float cover = clamp(0.5 - d * unit, 0.0, 1.0);
    return half4(float4(c * cover * (1.0 - line), 1.0 - (1.0 - cover) * (1.0 - line)));
}
"""

/** How far a lens above a bar is lifted (0 rest, 1 held): the bar under it swells and lightens. */
class LensLift {
    var value by mutableFloatStateOf(0f)
}

/** iPhone's bar swells to [grow] times its size, around its centre, while the bubble is held. */
fun Modifier.swellWith(lift: LensLift, grow: Float): Modifier = layout { m, c ->
    val g = if (GlassStyle.before) 1f else 1f + (grow - 1f) * lift.value.coerceIn(-.2f, 1.25f)
    val w = (c.maxWidth * g).roundToInt()
    val h = (c.maxHeight * g).roundToInt()
    val p = m.measure(Constraints.fixed(w, h))
    layout(c.maxWidth, c.maxHeight) { p.place((c.maxWidth - w) / 2, (c.maxHeight - h) / 2) }
}

object FittedGlass {
    /** Pixels of the recording in a dp. */
    const val UNIT = 3.1144f
    /** The held bubble: width of a tab, of a segment (x the item), height (x the bar); the items in it. */
    const val HELD_W = 1.313f
    const val HELD_W_SEGMENT = 1.387f
    const val HELD_H = 1.243f
    const val GLYPH = 1.1667f
    const val BAR_GROW = 1.08f
    const val SEGMENT_GROW = 1.065f

    @Volatile private var failed = Build.VERSION.SDK_INT < 33
    val available: Boolean get() = !failed

    private fun shader(src: String): Any? {
        if (failed || Build.VERSION.SDK_INT < 33) return null
        return try { RuntimeShader(src) } catch (t: Throwable) {
            failed = true; Log.e("FittedGlass", "AGSL failed: $t"); null
        }
    }

    fun newLens(): Any? = shader(LENS_FIT)

    /** The shaders of one glass surface. */
    class Surface {
        internal val sharp = shader(TONE_FIT)
        internal val heavy = shader(TONE_FIT)
        internal val shape = shader(SURFACE_FIT)
        val ok: Boolean get() = sharp != null && heavy != null && shape != null
    }

    // x*L + y*L*L + z*chroma + w, for the sharp and the heavily blurred layer.
    private val barSharp = floatArrayOf(0.3002f, -0.1722f, 0.1522f, 0.0f)
    private val barHeavy = floatArrayOf(0.5132f, -0.0698f, 0.8973f, 0.1478f)
    private val roundSharp = floatArrayOf(0.2010f, -0.0910f, 0.0970f, 0.0f)
    private val roundHeavy = floatArrayOf(0.6800f, -0.1950f, 0.9680f, 0.1250f)
    private val panelTone = floatArrayOf(.855f, -.465f, .88f, .125f)
    private val pill = floatArrayOf(0.7828f, 0.0540f, 1.1728f, -0.0422f)
    private const val HELD_LIGHT = 0.0492f

    fun heavySigmaPx(density: Float, clarity: Float): Float = 45f / UNIT * density * (1.5f - clarity)

    @RequiresApi(33)
    private fun blur(sigma: Float): RenderEffect {
        val r = ((sigma - .5f) / .57735f).coerceAtLeast(.05f)   // Android's radius to Skia's sigma
        return RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
    }

    @RequiresApi(33)
    private fun tone(sh: Any?, k: FloatArray, input: RenderEffect, dip: Float = 0f): RenderEffect {
        val s = sh as RuntimeShader
        s.setFloatUniform("k", k)
        s.setFloatUniform("dip", dip)
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(s, "content"), input)
    }

    private fun mix(a: FloatArray, b: FloatArray, t: Float) = FloatArray(4) { a[it] + (b[it] - a[it]) * t }

    /**
     * The whole material of one surface of [w] x [h], drawn in a layer padded by [pad]. [round]: 1 = a
     * round button, 0 = a bar; [panel]: a menu; [lift]: of the bubble above this bar.
     */
    @RequiresApi(33)
    fun surface(s: Surface, look: GlassLook, w: Float, h: Float, pad: Float, radius: Float, density: Float, round: Float, panel: Boolean, lift: Float): RenderEffect {
        val c = look.clarity
        var a = if (panel) FloatArray(4) else mix(barSharp, roundSharp, round)
        var b = if (panel) panelTone.copyOf() else mix(barHeavy, roundHeavy, round)
        if (!panel) b[3] += HELD_LIGHT * lift.coerceIn(0f, 1f) * (1f - round)
        // The transparency slider, around iPhone's glass in its middle: clearer = more of the page
        // itself; less see-through = an even grey.
        if (c > .505f) {
            val t = (c - .5f) * 1.5f
            a = mix(a, floatArrayOf(1f, 0f, 1f, 0f), t); b = mix(b, FloatArray(4), t)
        } else if (c < .495f) {
            val t = (.5f - c) * 1.6f
            a = mix(a, FloatArray(4), t); b = mix(b, floatArrayOf(.12f, 0f, .25f, .16f), t)
        }
        val heavy = tone(s.heavy, b, blur(heavySigmaPx(density, c)), if (panel) 0f else .023f * (1f - round))
        val body = if (panel && c <= .505f) heavy
        else RenderEffect.createBlendModeEffect(heavy, tone(s.sharp, a, blur(density / UNIT)), BlendMode.PLUS)
        val g = s.shape as RuntimeShader
        g.setFloatUniform("center", pad + w / 2f, pad + h / 2f)
        g.setFloatUniform("halfSize", w / 2f, h / 2f)
        g.setFloatUniform("unit", density / UNIT)
        g.setFloatUniform("circ", round)
        g.setFloatUniform("menu", if (panel) 1f else 0f)
        g.setFloatUniform("radius", min(radius, min(w, h) / 2f))
        return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(g, "content"), body)
    }

    /**
     * The bubble (and the resting selection it grows from), over a layer whose upper half ([w] x [h])
     * holds what is under it and whose lower half holds the items. [ink] null = iPhone's vibrant blue.
     */
    @RequiresApi(33)
    fun lens(sh: Any, w: Float, h: Float, cx: Float, cy: Float, hw: Float, hh: Float, density: Float, lift: Float, ink: FloatArray?, flat: FloatArray?): RenderEffect {
        val s = sh as RuntimeShader
        s.setFloatUniform("size", w, h)
        s.setFloatUniform("center", cx, cy)
        s.setFloatUniform("halfSize", hw, hh)
        s.setFloatUniform("unit", density / UNIT)
        s.setFloatUniform("lift", lift)
        s.setFloatUniform("pill", pill)
        s.setFloatUniform("flat_", flat ?: FloatArray(4))
        s.setFloatUniform("ink", ink ?: FloatArray(4))
        return RenderEffect.createRuntimeShaderEffect(s, "content")
    }
}
