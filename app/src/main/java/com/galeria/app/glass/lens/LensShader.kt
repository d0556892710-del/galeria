package com.galeria.app.glass.lens

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import kotlin.math.max
import kotlin.math.min

/*
 * Liquid Glass lens (iOS 26 tab bar) — one AGSL pass inside Android's UI renderer (HWUI).
 * Self-contained: needs only Android 13+ and Compose. Same file in Photos and in the camera.
 *
 * Its input ("content") is a live recording of everything under the lens. Nothing is a picture.
 *  - Magnification: the middle samples closer to the centre.
 *  - Refraction: in a bevel band along the rim the sample point is pushed OUTWARD along the edge
 *    normal (cubic), so the rim squeezes in what lies just outside: thick glass, not a tint.
 *    Still glass (bars, buttons) pulls INWARD instead, so its rim magnifies, as on iPhone.
 *  - Tone curve (still glass): what lies under the glass goes through iPhone's curve, measured on
 *    the recording: black 0 -> 31, a dark card 26 -> 55, photos keep about half their contrast.
 *    So the glass is darker over a black page than over photos, from the curve alone.
 *  - Dispersion: in the rim, six wavelengths bend by slightly different amounts (red least,
 *    violet most); the weights add to 1 per channel, so flat areas keep their colour and only
 *    edges and text break into a rainbow.
 *  - Highlights: a specular lobe on the rim along a light direction that turns as the lens moves,
 *    and a hairline of light on the border.
 *  - Depth: a soft shadow under the lens, a darker lower inside edge, a lighter upper one.
 * Pass "glass" draws the glass (and the resting selection pill); pass "glyphs" draws the items in
 * the selection colour, bent the same way, so only what is under the lens turns that colour.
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
uniform float bendK;
uniform float disp;
uniform float2 light;
uniform float spec;
uniform float dpx;
uniform float4 tint;
uniform float3 curve;
uniform float2 pillAd;
uniform float lift;
uniform float shadowA;
uniform float fg;
uniform float hlBg;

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
    // The lens: cubic, the outer edge of the bevel squeezes a wide strip of what lies outside into
    // a thin band. Still glass (bars, buttons): bendK 1.2 with an inward refr, so the rim magnifies
    // what lies under it, as measured on the iPhone recording (1.3x at 68% of the radius, 2x at 93%).
    float bend = pow(rim, bendK);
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
    float ca = c.a;
    if (curve.y > 0.0) {
        // Where nothing was recorded, the black page is under the glass (premultiplied: black).
        col = clamp(float3(curve.x) + curve.y * col + curve.z * col * col, 0.0, 1.0);
        ca = 1.0;
    }
    float ta = tint.a;
    // The resting pill keeps pillAd.x * brightness^pillAd.y of the glass under it: iPhone's pill
    // darkens a dark bar by ~46% and a bright one by ~27%.
    if (pillAd.x > 0.0 && ta > 0.0) {
        float L = dot(col, float3(0.2126, 0.7152, 0.0722));
        ta = ta * clamp(1.0 - pillAd.x * pow(max(L, 0.0001), pillAd.y), 0.0, 1.0);
    }
    col = mix(col, tint.rgb * ca, ta);
    col *= 1.0 - 0.12 * bend * max(n.y, 0.0) * lift;
    col += float3(0.05 * bend * max(-n.y, 0.0) * lift) * ca;
    col *= 1.0 - 0.30 * (1.0 - smoothstep(0.0, 2.0 * dpx, -d)) * lift;
    // Static glass (buttons, bars): the highlights go into this pass, as there is no glyph pass.
    float hb = clamp(hl + line, 0.0, 1.0) * hlBg;
    col = col * (1.0 - hb) + float3(hb) * ca;
    float4 o = float4(col, ca) * cover + float4(0.0, 0.0, 0.0, shadowAt(p)) * (1.0 - cover);
    return half4(o);
}
"""

/** Everything the lens pass needs for one frame, in pixels of the lens layer. */
class LensParams {
    var width = 0f; var height = 0f
    var cx = 0f; var cy = 0f
    var hw = 1f; var hh = 1f
    var rx = 1f; var ry = 1f
    var zoom = 1f; var refr = 0f; var band = 1f; var bendK = 3f; var disp = 0f
    var lx = 0f; var ly = -1f; var spec = 1f; var dp = 1f
    var tr = 0f; var tg = 0f; var tb = 0f; var ta = 0f
    /** Still glass: iPhone's tone curve c0 + c1·x + c2·x² on what is under it (c1 = 0: off). */
    var cv0 = 0f; var cv1 = 0f; var cv2 = 0f
    /** Resting pill: keeps pillAmp × brightness^pillPow of the glass under it (0 = a fixed tint). */
    var pillAmp = 0f; var pillPow = 0f
    var lift = 0f; var shadow = 0f
    /** 1 = draw the highlights in the glass pass (static glass without a glyph pass). */
    var hlBg = 0f
}

object LensFx {
    const val TAG = "GlassLens"

    /** Why AGSL is off, if it is (Android 12 and older, or a driver that refuses the shader). */
    var error: String? = if (Build.VERSION.SDK_INT < 33) "Android ${Build.VERSION.RELEASE}" else null
        private set
    val available: Boolean get() = error == null

    /** A compiled lens shader, typed Any so Android 11–12 never load the RuntimeShader class. */
    fun newShader(): Any? {
        if (Build.VERSION.SDK_INT < 33 || error != null) return null
        return try {
            RuntimeShader(LENS_AGSL)
        } catch (t: Throwable) {
            error = t.message ?: t.toString()
            Log.e(TAG, "AGSL failed: $error")
            null
        }
    }

    @RequiresApi(33)
    fun effect(shader: Any, p: LensParams, glyphs: Boolean): RenderEffect {
        val sh = shader as RuntimeShader
        sh.setFloatUniform("size", p.width, p.height)
        sh.setFloatUniform("center", p.cx, p.cy)
        sh.setFloatUniform("halfSize", p.hw, p.hh)
        sh.setFloatUniform("radii", max(p.rx, .5f), max(p.ry, .5f))
        sh.setFloatUniform("zoom", max(p.zoom, .2f))
        sh.setFloatUniform("refr", p.refr)
        sh.setFloatUniform("band", max(p.band, 1f))
        sh.setFloatUniform("bendK", p.bendK)
        sh.setFloatUniform("disp", p.disp)
        sh.setFloatUniform("light", p.lx, p.ly)
        sh.setFloatUniform("spec", p.spec)
        sh.setFloatUniform("dpx", p.dp)
        sh.setFloatUniform("tint", p.tr, p.tg, p.tb, p.ta)
        sh.setFloatUniform("curve", p.cv0, p.cv1, p.cv2)
        sh.setFloatUniform("pillAd", p.pillAmp, p.pillPow)
        sh.setFloatUniform("lift", p.lift)
        sh.setFloatUniform("shadowA", p.shadow)
        sh.setFloatUniform("fg", if (glyphs) 1f else 0f)
        sh.setFloatUniform("hlBg", p.hlBg)
        return RenderEffect.createRuntimeShaderEffect(sh, "content")
    }

    /**
     * The same optics on a still glass surface (a button, a bar) of [w] × [h], drawn in a layer
     * padded by [pad] on every side: rim refraction, a soft rainbow, highlights along [angle]
     * (radians, toward the light). The rim pulls inward, so what lies under it is magnified, as on
     * iPhone (measured by matching scrolled frames of the recording). [strength] scales the refraction (the glass
     * mode: Clear bends the most, Frosted the least).
     */
    @RequiresApi(33)
    fun surface(shader: Any, cfg: LensConfig, w: Float, h: Float, pad: Float, radius: Float, angle: Float, dp: Float, strength: Float, curve: FloatArray? = null): RenderEffect {
        val p = LensParams()
        p.width = w + 2f * pad; p.height = h + 2f * pad
        p.cx = pad + w / 2f; p.cy = pad + h / 2f
        p.hw = w / 2f; p.hh = h / 2f
        val r = min(radius, min(w, h) / 2f)
        p.rx = r; p.ry = r
        if (com.galeria.app.glass.GlassStyle.before) {
            // Version 4.12: the rim folds in what lies just outside (cubic), no magnification.
            p.zoom = 1f
            p.refr = 8f * dp * strength
            p.band = min(w, h) / 2f * .5f
            p.bendK = 3f
            p.disp = .35f
            p.spec = .7f
        } else {
            // Fitted to the iPhone recording: the rim pulls inward, and a round button magnifies
            // what lies under it as a whole (1.19x), as iPhone's search button does.
            p.zoom = if (kotlin.math.abs(w - h) < 1.5f * dp) 1.19f else 1f
            p.refr = -cfg.surfRefr.value * dp * strength
            p.band = min(w, h) / 2f * cfg.surfBand.value
            p.bendK = 2.9f
            p.disp = cfg.surfDisp.value
            p.spec = cfg.surfSpec.value
        }
        p.lx = kotlin.math.cos(angle); p.ly = kotlin.math.sin(angle)
        p.dp = dp
        p.ta = 0f
        p.lift = .7f
        p.shadow = 0f
        p.hlBg = 1f
        if (curve != null) { p.cv0 = curve[0]; p.cv1 = curve[1]; p.cv2 = curve[2] }
        return effect(shader, p, glyphs = false)
    }
}
