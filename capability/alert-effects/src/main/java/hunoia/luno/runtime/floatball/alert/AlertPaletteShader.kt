package hunoia.luno.runtime.floatball.alert

import android.graphics.RuntimeShader
import androidx.compose.ui.graphics.toArgb

/**
 * 调色板 AGSL 声明与取色助手：`paletteCount` + [hunoia.luno.config.model.alert.AlertLimits.MaxPaletteColors] 色
 * + `paletteMode`（[hunoia.luno.config.model.alert.GradientMode] 的 ordinal：0 硬分段 / 1 sRGB / 2 线性光 /
 * 3 OKLab / 4 色相环）。
 *
 * `paletteAt` 默认在相邻两色之间按 `paletteMode` 插值（末色接回首色），局部比例再过 `paletteEasing`
 * （GradientEasing ordinal：0 线性 / 1 柔和 / 2 缓入 / 3 缓出）；0 = 按段取纯色
 * （与 CPU 侧 `sampleArgb(..., GradientMode.HardBands)` 同口径）。单色恒 `palette0`。
 */
internal const val PALETTE_DECL = """
    uniform float paletteCount;
    uniform float paletteMode;
    uniform float paletteEasing;
    layout(color) uniform half4 palette0;
    layout(color) uniform half4 palette1;
    layout(color) uniform half4 palette2;
    layout(color) uniform half4 palette3;
    layout(color) uniform half4 palette4;
    layout(color) uniform half4 palette5;
    layout(color) uniform half4 palette6;
    layout(color) uniform half4 palette7;
    layout(color) uniform half4 palette8;
    layout(color) uniform half4 palette9;

    half4 paletteNth(float fi) {
        float i = mod(fi, max(paletteCount, 1.0));
        if (i < 0.5) return palette0;
        if (i < 1.5) return palette1;
        if (i < 2.5) return palette2;
        if (i < 3.5) return palette3;
        if (i < 4.5) return palette4;
        if (i < 5.5) return palette5;
        if (i < 6.5) return palette6;
        if (i < 7.5) return palette7;
        if (i < 8.5) return palette8;
        return palette9;
    }

    float srgbToLin(float c) { return c <= 0.04045 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4); }
    float linToSrgb(float c) { return c <= 0.0031308 ? c * 12.92 : 1.055 * pow(c, 1.0 / 2.4) - 0.055; }
    float3 srgbToLinear3(float3 c) { return float3(srgbToLin(c.r), srgbToLin(c.g), srgbToLin(c.b)); }
    float3 linearToSrgb3(float3 c) { return float3(linToSrgb(c.r), linToSrgb(c.g), linToSrgb(c.b)); }
    float cbrt_(float x) { return sign(x) * pow(abs(x), 1.0 / 3.0); }
    float3 linearToOklab3(float3 c) {
        float l = 0.4122214708 * c.r + 0.5363325363 * c.g + 0.0514459929 * c.b;
        float m = 0.2119034982 * c.r + 0.6806995451 * c.g + 0.1073969566 * c.b;
        float s = 0.0883024619 * c.r + 0.2817188376 * c.g + 0.6299787005 * c.b;
        float lc = cbrt_(l); float mc = cbrt_(m); float sc = cbrt_(s);
        return float3(
            0.2104542553 * lc + 0.7936177850 * mc - 0.0040720468 * sc,
            1.9779984951 * lc - 2.4285922050 * mc + 0.4505937099 * sc,
            0.0259040371 * lc + 0.7827717662 * mc - 0.8086757660 * sc);
    }
    float3 oklabToLinear3(float3 c) {
        float lc = c.r + 0.3963377774 * c.g + 0.2158037573 * c.b;
        float mc = c.r - 0.1055613458 * c.g - 0.0638541728 * c.b;
        float sc = c.r - 0.0894841775 * c.g - 1.2914855480 * c.b;
        float l = lc * lc * lc; float m = mc * mc * mc; float s = sc * sc * sc;
        return float3(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
    }
    float3 rgbToHsv3(float3 c) {
        float mx = max(c.r, max(c.g, c.b));
        float mn = min(c.r, min(c.g, c.b));
        float d = mx - mn;
        float h = 0.0;
        if (d > 0.00001) {
            if (mx == c.r) h = mod((c.g - c.b) / d, 6.0);
            else if (mx == c.g) h = (c.b - c.r) / d + 2.0;
            else h = (c.r - c.g) / d + 4.0;
            h *= 60.0;
        }
        float s = mx <= 0.0 ? 0.0 : d / mx;
        return float3(h, s, mx);
    }
    float3 hsvToRgb3(float3 c) {
        float h = mod(c.r, 360.0) / 60.0;
        float s = c.g; float v = c.b;
        float cc = v * s;
        float xx = cc * (1.0 - abs(mod(h, 2.0) - 1.0));
        float3 rgb = float3(0.0);
        if (h < 1.0) rgb = float3(cc, xx, 0.0);
        else if (h < 2.0) rgb = float3(xx, cc, 0.0);
        else if (h < 3.0) rgb = float3(0.0, cc, xx);
        else if (h < 4.0) rgb = float3(0.0, xx, cc);
        else if (h < 5.0) rgb = float3(xx, 0.0, cc);
        else rgb = float3(cc, 0.0, xx);
        return rgb + float3(v - cc);
    }

    float applyPaletteEase(float f) {
        if (paletteEasing < 0.5) return f;
        if (paletteEasing < 1.5) return f * f * (3.0 - 2.0 * f);
        if (paletteEasing < 2.5) return f * f;
        return 1.0 - (1.0 - f) * (1.0 - f);
    }

    half4 paletteAt(float s) {
        if (paletteCount < 1.5) return palette0;
        float x = s * paletteCount;
        float fi = floor(x);
        if (paletteMode < 0.5) return paletteNth(fi);
        half4 c0h = paletteNth(fi);
        half4 c1h = paletteNth(fi + 1.0);
        float f = applyPaletteEase(x - fi);
        float4 c0 = float4(float(c0h.r), float(c0h.g), float(c0h.b), float(c0h.a));
        float4 c1 = float4(float(c1h.r), float(c1h.g), float(c1h.b), float(c1h.a));
        float4 r = float4(0.0);
        if (paletteMode < 1.5) {
            r = mix(c0, c1, f);
        } else if (paletteMode < 2.5) {
            float3 m = mix(srgbToLinear3(c0.rgb), srgbToLinear3(c1.rgb), f);
            r = float4(linearToSrgb3(m), mix(c0.a, c1.a, f));
        } else if (paletteMode < 3.5) {
            float3 m = mix(linearToOklab3(srgbToLinear3(c0.rgb)), linearToOklab3(srgbToLinear3(c1.rgb)), f);
            r = float4(linearToSrgb3(oklabToLinear3(m)), mix(c0.a, c1.a, f));
        } else {
            float3 h0 = rgbToHsv3(c0.rgb);
            float3 h1 = rgbToHsv3(c1.rgb);
            float dh = h1.r - h0.r;
            if (dh > 180.0) dh -= 360.0;
            if (dh < -180.0) dh += 360.0;
            float h = mod(h0.r + dh * f + 360.0, 360.0);
            float sat = mix(h0.g, h1.g, f);
            float vv = mix(h0.b, h1.b, f);
            r = float4(hsvToRgb3(float3(h, sat, vv)), mix(c0.a, c1.a, f));
        }
        return half4(half(r.r), half(r.g), half(r.b), half(r.a));
    }
"""

/** 写入调色板 AGSL uniforms（paletteCount + 上限色 + 取色口径；空色表回退首色）。 */
internal fun setPaletteUniforms(shader: RuntimeShader, palette: AlertPaletteColors) {
    val n = palette.colors.size.coerceIn(1, hunoia.luno.config.model.alert.AlertLimits.MaxPaletteColors)
    shader.setFloatUniform("paletteCount", n.toFloat())
    shader.setFloatUniform("paletteMode", palette.gradientMode.ordinal.toFloat())
    shader.setFloatUniform("paletteEasing", palette.gradientEasing.ordinal.toFloat())
    val argb = palette.colors.map { it.copy(alpha = 1f).toArgb() }
    for (i in 0 until hunoia.luno.config.model.alert.AlertLimits.MaxPaletteColors) {
        shader.setColorUniform("palette$i", argb[i % argb.size])
    }
}
