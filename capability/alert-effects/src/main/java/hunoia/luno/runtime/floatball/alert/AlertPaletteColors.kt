package hunoia.luno.runtime.floatball.alert

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import hunoia.luno.config.model.alert.GradientEasing
import hunoia.luno.config.model.alert.GradientMode
import kotlin.math.abs

/**
 * 解析好的调色板（Compose 侧）：1–[hunoia.luno.config.model.alert.AlertLimits.MaxPaletteColors] 色。
 *
 * 取色口径（需求确认）：边缘按周长、粒子按序号、胶囊 / 球环按角度；单色恒纯色。
 * 周长 / 角度采样按 [gradientMode]/[gradientEasing] 在 [sampleArgb] 里分桶或插值（AGSL 同口径）；
 * 粒子按序号取色本就是逐颗离散，仍走 [at]。
 */
class AlertPaletteColors(
    val colors: List<Color>,
    val gradientMode: GradientMode = GradientMode.HardBands,
    val gradientEasing: GradientEasing = GradientEasing.Linear,
) {
    init {
        require(colors.isNotEmpty()) { "palette needs at least one color" }
    }

    /** 预转 ARGB：绘制期按周长采样是逐帧热路径，不在每帧做 Color → Int 往返。 */
    private val argb: IntArray = IntArray(colors.size) { colors[it].toArgb() }

    /** 不透明 ARGB：AGSL color uniform 每帧复用，避免在绘制期构造 `colors.map { ... }`。 */
    val opaqueArgb: IntArray = IntArray(colors.size) { colors[it].copy(alpha = 1f).toArgb() }

    val isSingle: Boolean get() = colors.size == 1

    /** 归一化位置（周长 / 相位）取色；单色返回唯一色，多色按 [gradientMode] 插值或分桶。 */
    fun sample(t: Float): Color = if (isSingle) colors[0] else Color(sampleArgb(argb, t, gradientMode, gradientEasing))

    /** 按序号取色（粒子）；单色返回唯一色。 */
    fun at(index: Int): Color {
        if (isSingle) return colors[0]
        return colors[abs(index) % colors.size]
    }
}

/** [AlertPaletteSpec] → 渲染用颜色；[fallback] 是未选调色板时的单色（主题解析后）。 */
fun AlertPaletteSpec.toColors(fallback: Color): AlertPaletteColors {
    val list = colors.map { Color(it) }
    return AlertPaletteColors(
        colors = if (list.isEmpty()) listOf(fallback) else list,
        gradientMode = gradientMode,
        gradientEasing = gradientEasing,
    )
}
