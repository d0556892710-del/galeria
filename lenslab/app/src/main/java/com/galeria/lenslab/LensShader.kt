package com.galeria.lenslab

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import kotlin.math.max

/**
 * The moving lens of the iOS 26 tab bar, as one AGSL pass that runs inside Android's own UI
 * renderer (HWUI). Its input ("content") is a live recording of everything under the lens:
 * the page, the bar's glass, the search button. Nothing here is a picture.
 *
 *  - Magnification: the middle samples closer to the centre (content looks bigger).
 *  - Refraction: inside a bevel band along the rim the sample point is pushed OUTWARD along the
 *    edge normal, so the rim shows what lies just outside the lens, squeezed and bent: a thick
 *    piece of glass, not a flat tint.
 *  - Dispersion: in the rim, six wavelengths are refracted by slightly different amounts and
 *    recombined. Red bends least, violet most; the weights add up to 1 per channel, so a flat
 *    area stays its colour and only edges and text break into a rainbow.
 *  - Highlights: a specular lobe on the rim along a light direction that turns as the lens
 *    moves, plus a hairline of light on the border.
 *  - Depth: a soft shadow under the lens, a darker lower inside edge, a lighter upper one.
 *
 * Pass 0 draws the glass over the bar (and the dark selection pill at rest). Pass 1 draws the
 * tab glyphs in the selection colour, bent exactly the same way, so whatever is under the lens
 * turns blue and everything outside stays white, as on iPhone.
 */
private const val LENS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float2 center;
uniform float2 halfSize;
uniform float2 radii;
uniform float zoom;
uniform float refr;
uniform float band;
uniform float disp;
uniform float2 light;
uniform float spec;
uniform float dpx;
uniform float4 tint;
uniform float lift;
uniform float shadowA;
uniform float fg;

// Distance to a rounded rectangle whose corners are quarter ellipses (radii.x by radii.y):
// x = signed distance (negative inside), yz = outward normal.
float3 sdf(float2 p) {
    float sx = p.x < 0.0 ? -1.0 : 1.0;
    float sy = p.y < 0.0 ? -1.0 : 1.0;
    float2 q = abs(p) - (halfSize - radii);
    if (q.x > 0.0 && q.y > 0.0) {
        float2 qr = q / radii;
        float k = length(qr);
        float2 g = q / (radii * radii);
        float gl = max(length(g), 0.0001);
        float2 n = g / gl;
        return float3((k - 1.0) * k / gl, n.x * sx, n.y * sy);
    }
    float dx = q.x - radii.x;
    float dy = q.y - radii.y;
    if (dx > dy) {
        return float3(dx, sx, 0.0);
    }
    return float3(dy, 0.0, sy);
}

float shadowAt(float2 p) {
    float3 s2 = sdf(p - float2(0.0, 2.5 * dpx));
    float sd = max(s2.x, 0.0) / (8.0 * dpx);
    return shadowA * exp(-sd * sd);
}

half4 main(float2 xy) {
    float2 p = xy - center;
    float3 s = sdf(p);
    float d = s.x;
    float2 n = float2(s.y, s.z);
    if (d > 0.5) {
        if (fg > 0.5) {
            return half4(0.0);
        }
        return half4(0.0, 0.0, 0.0, shadowAt(p));
    }
    float cover = clamp(0.5 - d, 0.0, 1.0);
    float rim = 1.0 - clamp(-d / band, 0.0, 1.0);
    // Cubic: the outer edge of the bevel squeezes a wide strip of what lies outside into a
    // thin band (the thick-glass rim on iPhone), the inner part bends only a little.
    float bend = rim * rim * rim;
    float2 src = center + p / zoom + n * (refr * bend);
    float2 tot = src - xy;
    float dd = disp * rim;
    float2 lo = float2(0.5);
    float2 hi = size - float2(0.5);
    float4 c;
    if (dd > 0.002) {
        float4 c0 = float4(content.eval(clamp(xy + tot * (1.0 - 1.0 * dd), lo, hi)));
        float4 c1 = float4(content.eval(clamp(xy + tot * (1.0 - 0.6 * dd), lo, hi)));
        float4 c2 = float4(content.eval(clamp(xy + tot * (1.0 - 0.2 * dd), lo, hi)));
        float4 c3 = float4(content.eval(clamp(xy + tot * (1.0 + 0.2 * dd), lo, hi)));
        float4 c4 = float4(content.eval(clamp(xy + tot * (1.0 + 0.6 * dd), lo, hi)));
        float4 c5 = float4(content.eval(clamp(xy + tot * (1.0 + 1.0 * dd), lo, hi)));
        float3 rgb = c0.rgb * float3(0.4167, 0.0196, 0.0)
                   + c1.rgb * float3(0.3333, 0.2157, 0.0)
                   + c2.rgb * float3(0.0833, 0.3922, 0.0204)
                   + c3.rgb * float3(0.0, 0.2941, 0.2449)
                   + c4.rgb * float3(0.0, 0.0784, 0.4082)
                   + c5.rgb * float3(0.1667, 0.0, 0.3265);
        float a = (c0.a + c1.a + c2.a + c3.a + c4.a + c5.a) / 6.0;
        c = float4(rgb, a);
    } else {
        c = float4(content.eval(clamp(src, lo, hi)));
    }

    float ndl = dot(n, light);
    float lobe = pow(max(ndl, 0.0), 5.0) * 0.55 + pow(max(-ndl, 0.0), 5.0) * 0.85;
    float hl = clamp(lobe * pow(rim, 6.0) * spec * (0.2 + 0.8 * lift), 0.0, 1.0);
    float line = (1.0 - smoothstep(0.0, 1.6 * dpx, -d)) * 0.22 * spec * (0.3 + 0.7 * lift);

    if (fg > 0.5) {
        float4 o = c * cover;
        float h = clamp(hl + line, 0.0, 1.0) * cover;
        return half4(o.rgb * (1.0 - h) + float3(h), o.a * (1.0 - h) + h);
    }

    float3 col = c.rgb;
    col = mix(col, tint.rgb * c.a, tint.a);
    col *= 1.0 - 0.12 * bend * max(n.y, 0.0) * lift;
    col += float3(0.05 * bend * max(-n.y, 0.0) * lift) * c.a;
    col *= 1.0 - 0.30 * (1.0 - smoothstep(0.0, 2.0 * dpx, -d)) * lift;
    float4 o = float4(col, c.a) * cover + float4(0.0, 0.0, 0.0, shadowAt(p)) * (1.0 - cover);
    return half4(o);
}
"""

/** The bar's own glass edge: inside a bezel band the page is sampled from further inside. */
private const val BEZEL_AGSL = """
uniform shader content;
uniform float2 origin;
uniform float2 size;
uniform float radius;
uniform float bezel;
uniform float strength;

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 c = coord - origin - halfSize;
    float2 q = abs(c) - (halfSize - float2(radius));
    float dist = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
    float t = -dist;
    if (t > 0.0 && t < bezel) {
        float k = 1.0 - t / bezel;
        float m = k * k * (1.6 - 0.6 * k);
        float2 s = float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);
        float2 n;
        if (q.x > 0.0 && q.y > 0.0) {
            n = normalize(q) * s;
        } else if (q.x > q.y) {
            n = float2(s.x, 0.0);
        } else {
            n = float2(0.0, s.y);
        }
        coord -= n * m * strength;
    }
    return content.eval(coord);
}
"""

/** Everything the lens pass needs for one frame, in pixels of the lens layer. */
class LensParams(
    var width: Float = 0f, var height: Float = 0f,
    var cx: Float = 0f, var cy: Float = 0f,
    var hw: Float = 1f, var hh: Float = 1f,
    var rx: Float = 1f, var ry: Float = 1f,
    var zoom: Float = 1f, var refr: Float = 0f, var band: Float = 1f, var disp: Float = 0f,
    var lx: Float = 0f, var ly: Float = -1f, var spec: Float = 1f, var dp: Float = 1f,
    var tr: Float = 0f, var tg: Float = 0f, var tb: Float = 0f, var ta: Float = 0f,
    var lift: Float = 0f, var shadow: Float = 0f,
)

object Fx {
    const val TAG = "LensLab"

    /** AGSL needs Android 13; the reason it is off, if it is. */
    var agslError: String? = if (Build.VERSION.SDK_INT < 33) "Android ${Build.VERSION.RELEASE} (AGSL needs Android 13)" else null
        private set
    val agsl: Boolean get() = agslError == null
    val blur: Boolean get() = Build.VERSION.SDK_INT >= 31

    @RequiresApi(33)
    fun newLens(): RuntimeShader? = compile { RuntimeShader(LENS_AGSL) }

    @RequiresApi(33)
    fun newBezel(): RuntimeShader? = compile { RuntimeShader(BEZEL_AGSL) }

    @RequiresApi(33)
    private fun compile(make: () -> RuntimeShader): RuntimeShader? = try {
        make()
    } catch (t: Throwable) {
        agslError = t.message ?: t.toString()
        Log.e(TAG, "AGSL failed: $agslError")
        null
    }

    @RequiresApi(33)
    fun lens(sh: RuntimeShader, p: LensParams, fg: Boolean): RenderEffect {
        sh.setFloatUniform("size", p.width, p.height)
        sh.setFloatUniform("center", p.cx, p.cy)
        sh.setFloatUniform("halfSize", p.hw, p.hh)
        sh.setFloatUniform("radii", max(p.rx, .5f), max(p.ry, .5f))
        sh.setFloatUniform("zoom", max(p.zoom, .2f))
        sh.setFloatUniform("refr", p.refr)
        sh.setFloatUniform("band", max(p.band, 1f))
        sh.setFloatUniform("disp", p.disp)
        sh.setFloatUniform("light", p.lx, p.ly)
        sh.setFloatUniform("spec", p.spec)
        sh.setFloatUniform("dpx", p.dp)
        sh.setFloatUniform("tint", p.tr, p.tg, p.tb, p.ta)
        sh.setFloatUniform("lift", p.lift)
        sh.setFloatUniform("shadowA", p.shadow)
        sh.setFloatUniform("fg", if (fg) 1f else 0f)
        return RenderEffect.createRuntimeShaderEffect(sh, "content")
    }

    /** Blur, then saturation; with the bezel shader first when there is one. */
    @RequiresApi(31)
    fun glass(blurPx: Float, saturation: Float, bezel: RenderEffect?): RenderEffect {
        val b = max(blurPx, .5f)
        val blur = if (bezel != null) RenderEffect.createBlurEffect(b, b, bezel, Shader.TileMode.CLAMP)
        else RenderEffect.createBlurEffect(b, b, Shader.TileMode.CLAMP)
        if (saturation == 1f) return blur
        val m = ColorMatrix().apply { setSaturation(saturation) }
        return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(m), blur)
    }

    @RequiresApi(33)
    fun bezel(sh: RuntimeShader, pad: Float, w: Float, h: Float, r: Float, bezel: Float, strength: Float): RenderEffect {
        sh.setFloatUniform("origin", pad, pad)
        sh.setFloatUniform("size", w, h)
        sh.setFloatUniform("radius", r)
        sh.setFloatUniform("bezel", bezel)
        sh.setFloatUniform("strength", strength)
        return RenderEffect.createRuntimeShaderEffect(sh, "content")
    }
}
