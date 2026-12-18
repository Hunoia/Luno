package hunoia.luno.config.model.alert

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 渐变数学（纯 JVM，无 Compose / android 依赖，可单测）：
 * 色彩空间插值 + 缓动 + 采样/色标生成。**渲染端 AGSL 与这里必须同口径**（改动同步 AGSL `paletteAt`）。
 *
 * - 动效 / 屏缘 / 色带预览按**环形**取色（末色接回首色）。
 * - 页面背景 / 导出卡的 Linear / Radial / Mirror 按**首尾跨度**取色（首色 → 末色，不回首）。
 * - Sweep 与预览走环形。
 */

/** 缓动曲线：把一段的局部比例 f∈[0,1] 映射为缓动后的比例。 */
fun applyGradientEasing(
    easing: GradientEasing,
    fraction: Float,
): Float {
    val f = fraction.coerceIn(0f, 1f)
    return when (easing) {
        GradientEasing.Linear -> f
        GradientEasing.Smooth -> f * f * (3f - 2f * f)
        GradientEasing.EaseIn -> f * f
        GradientEasing.EaseOut -> 1f - (1f - f) * (1f - f)
    }
}

/** 两色 ARGB 在指定色彩空间里插值（[GradientMode.HardBands] 时按下限取整色）。 */
fun blendArgb(
    mode: GradientMode,
    from: Int,
    to: Int,
    fraction: Float,
): Int {
    val f = fraction.coerceIn(0f, 1f)
    return when (mode) {
        GradientMode.HardBands -> if (f < 0.5f) from else to
        GradientMode.Srgb -> lerpArgb(from, to, f)
        GradientMode.LinearLight -> blendLinearLight(from, to, f)
        GradientMode.Oklab -> blendOklab(from, to, f)
        GradientMode.HueRing -> blendHue(from, to, f)
    }
}

/** 两色 ARGB 线性插值（四通道同权；sRGB 空间）。 */
fun lerpArgb(
    from: Int,
    to: Int,
    fraction: Float,
): Int {
    val f = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val a = (from ushr shift) and 0xFF
        val b = (to ushr shift) and 0xFF
        return (a + (b - a) * f).roundToInt().coerceIn(0, 0xFF)
    }
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

/**
 * 环形取色（动效屏缘 / 预览色带 / Sweep）：[t] 归一化到 0..1，按 [mode] 分桶或定位相邻两色
 * 并插值（末色接回首色），每段局部比例先过 [easing]。单色恒返回唯一色；空表返回 0。
 */
fun sampleGradientArgb(
    colors: IntArray,
    t: Float,
    mode: GradientMode = GradientMode.HardBands,
    easing: GradientEasing = GradientEasing.Linear,
): Int {
    if (colors.isEmpty()) return 0
    if (colors.size == 1) return colors[0]
    val n = colors.size
    val norm = ((t % 1f) + 1f) % 1f
    if (mode == GradientMode.HardBands) {
        // 与 AGSL 的 paletteNth(floor(s * paletteCount)) 同口径：一段一个纯色。
        return colors[(norm * n).toInt().coerceIn(0, n - 1)]
    }
    val x = norm * n
    val index = x.toInt().coerceIn(0, n - 1)
    return blendArgb(mode, colors[index], colors[(index + 1) % n], applyGradientEasing(easing, x - index))
}

/**
 * 首尾跨度取色（Linear / Radial / Mirror）：[t] 夹到 0..1，首色在 0、末色在 1，不回首。
 * 空表返回 0；单色返回唯一色。
 */
fun sampleGradientSpanArgb(
    colors: IntArray,
    t: Float,
    mode: GradientMode = GradientMode.HardBands,
    easing: GradientEasing = GradientEasing.Linear,
): Int {
    if (colors.isEmpty()) return 0
    if (colors.size == 1) return colors[0]
    val n = colors.size
    val norm = t.coerceIn(0f, 1f)
    if (mode == GradientMode.HardBands) {
        return colors[(norm * n).toInt().coerceIn(0, n - 1)]
    }
    val x = norm * (n - 1)
    val index = x.toInt().coerceIn(0, n - 2)
    return blendArgb(mode, colors[index], colors[index + 1], applyGradientEasing(easing, x - index))
}

/**
 * 预采样成 [samples] 个等距色标，供 Compose `Brush` / Canvas 渐变使用（让背景、查看页、
 * 导出卡、预览都按同一 [mode]/[easing] 过渡）。硬分段或单色直接返回原色表。
 * [ring] = true 走环形（Sweep / 预览色带），false 走首尾跨度（Linear / Radial / Mirror）。
 */
fun gradientStops(
    colors: List<Int>,
    mode: GradientMode,
    easing: GradientEasing = GradientEasing.Linear,
    samples: Int = 64,
    ring: Boolean = false,
): List<Int> {
    if (colors.isEmpty()) return emptyList()
    if (colors.size == 1 || mode == GradientMode.HardBands) return colors
    val n = samples.coerceAtLeast(2)
    val argb = colors.toIntArray()
    return List(n) { i ->
        val t = i.toFloat() / (n - 1)
        if (ring) sampleGradientArgb(argb, t, mode, easing) else sampleGradientSpanArgb(argb, t, mode, easing)
    }
}

// --- 色彩空间插值（Kotlin 与 AGSL 同口径，改动务必两边同步） ---

private fun srgbToLinear(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun linearToSrgb(c: Float): Float = if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f

private fun linearToOklab(
    r: Float,
    g: Float,
    b: Float,
): FloatArray {
    val l = 0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b
    val m = 0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b
    val s = 0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b
    val lc = cbrt(l)
    val mc = cbrt(m)
    val sc = cbrt(s)
    return floatArrayOf(
        0.2104542553f * lc + 0.7936177850f * mc - 0.0040720468f * sc,
        1.9779984951f * lc - 2.4285922050f * mc + 0.4505937099f * sc,
        0.0259040371f * lc + 0.7827717662f * mc - 0.8086757660f * sc,
    )
}

private fun oklabToLinear(
    labL: Float,
    labA: Float,
    labB: Float,
): FloatArray {
    val lc = labL + 0.3963377774f * labA + 0.2158037573f * labB
    val mc = labL - 0.1055613458f * labA - 0.0638541728f * labB
    val sc = labL - 0.0894841775f * labA - 1.2914855480f * labB
    val l = lc * lc * lc
    val m = mc * mc * mc
    val s = sc * sc * sc
    return floatArrayOf(
        4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s,
        -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s,
        -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s,
    )
}

private fun cbrt(x: Float): Float = Math.cbrt(x.toDouble()).toFloat()

private fun alphaLerp(
    from: Int,
    to: Int,
    f: Float,
): Int {
    val a = (from ushr 24) and 0xFF
    val b = (to ushr 24) and 0xFF
    return (a + (b - a) * f).roundToInt().coerceIn(0, 0xFF)
}

private fun blendLinearLight(
    from: Int,
    to: Int,
    f: Float,
): Int {
    fun chan(shift: Int): Int {
        val a = srgbToLinear(((from ushr shift) and 0xFF) / 255f)
        val b = srgbToLinear(((to ushr shift) and 0xFF) / 255f)
        return (linearToSrgb(a + (b - a) * f) * 255f).roundToInt().coerceIn(0, 255)
    }
    return (alphaLerp(from, to, f) shl 24) or (chan(16) shl 16) or (chan(8) shl 8) or chan(0)
}

private fun blendOklab(
    from: Int,
    to: Int,
    f: Float,
): Int {
    fun dec(argb: Int): FloatArray = linearToOklab(
        srgbToLinear(((argb ushr 16) and 0xFF) / 255f),
        srgbToLinear(((argb ushr 8) and 0xFF) / 255f),
        srgbToLinear((argb and 0xFF) / 255f),
    )
    val a = dec(from)
    val b = dec(to)
    val lin = oklabToLinear(
        a[0] + (b[0] - a[0]) * f,
        a[1] + (b[1] - a[1]) * f,
        a[2] + (b[2] - a[2]) * f,
    )
    fun chan(v: Float): Int = (linearToSrgb(v.coerceIn(0f, 1f)) * 255f).roundToInt().coerceIn(0, 255)
    return (alphaLerp(from, to, f) shl 24) or (chan(lin[0]) shl 16) or (chan(lin[1]) shl 8) or chan(lin[2])
}

private fun blendHue(
    from: Int,
    to: Int,
    f: Float,
): Int {
    val (h1, s1, v1) = argbToHsv(from)
    val (h2, s2, v2) = argbToHsv(to)
    var dh = h2 - h1
    if (dh > 180f) dh -= 360f
    if (dh < -180f) dh += 360f
    val h = ((h1 + dh * f) % 360f + 360f) % 360f
    val s = s1 + (s2 - s1) * f
    val v = v1 + (v2 - v1) * f
    val rgb = hsvToArgb(h, s, v)
    return (alphaLerp(from, to, f) shl 24) or (rgb and 0x00FFFFFF)
}
