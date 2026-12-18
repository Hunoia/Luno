package hunoia.luno.runtime.floatball.alert

import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.GradientEasing
import hunoia.luno.config.model.alert.GradientMode
import hunoia.luno.config.model.alert.sampleGradientArgb
import hunoia.luno.config.model.alert.blendArgb as configBlendArgb
import hunoia.luno.config.model.alert.lerpArgb as configLerpArgb

/**
 * 下发给渲染层的调色板：ARGB 色表（1–[AlertLimits.MaxPaletteColors] 色）+ 取色口径
 * [GradientMode] + 缓动 [GradientEasing]。
 *
 * 纯 JVM（不含 Compose），随 [AlertLayerPlan] 携带；渲染端用 [toColors] 转成 Compose 颜色并给
 * 一个单色回退。`colors` 为 ARGB 整数（[hunoia.luno.config.model.ColorSpec.customColor] 同构）。
 */
data class AlertPaletteSpec(
    val colors: List<Int> = emptyList(),
    val gradientMode: GradientMode = GradientMode.HardBands,
    val gradientEasing: GradientEasing = GradientEasing.Linear,
) {
    val isSingle: Boolean get() = colors.size == 1
}

fun AlertPalette.toSpec(easing: GradientEasing = GradientEasing.Linear): AlertPaletteSpec = AlertPaletteSpec(
    colors = colors.take(AlertLimits.MaxPaletteColors),
    gradientMode = gradientMode,
    gradientEasing = easing,
)

/**
 * 多色**环形**取色（纯 JVM，可单测）：委托 [sampleGradientArgb]，按 [mode]/[easing] 分桶或插值，
 * 末色与首色相接（AGSL 侧 `paletteAt` 同口径实现，改动务必两边同步）。
 */
fun sampleArgb(
    colors: IntArray,
    t: Float,
    mode: GradientMode = GradientMode.HardBands,
    easing: GradientEasing = GradientEasing.Linear,
): Int = sampleGradientArgb(colors, t, mode, easing)

/** 两色 ARGB 在指定色彩空间里插值（委托 core/config 的共享实现）。 */
fun blendArgb(
    mode: GradientMode,
    from: Int,
    to: Int,
    fraction: Float,
): Int = configBlendArgb(mode, from, to, fraction)

/** 两色 ARGB 线性插值（sRGB 空间；委托共享实现）。 */
fun lerpArgb(
    from: Int,
    to: Int,
    fraction: Float,
): Int = configLerpArgb(from, to, fraction)
