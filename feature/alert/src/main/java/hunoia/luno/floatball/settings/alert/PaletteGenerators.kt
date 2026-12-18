package hunoia.luno.floatball.settings.alert

import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.argbToHsv
import hunoia.luno.config.model.alert.hsvToArgb
import hunoia.luno.config.model.alert.hueRingArgb

/** 和谐色生成算法（设置页「生成」区）。 */
enum class PaletteGenerateAlgo {
    /** 色环上基色两侧等距偏移（±30°/±60°…），温和过渡。 */
    Analogous,

    /** 基色与补色交替，高对比。 */
    Complementary,

    /** 色环 120° 均布（红 / 黄 / 蓝构架）。 */
    Triadic,

    /** 同色相不同明度梯度（浅 → 深）。 */
    Shades,

    /** 分裂互补：基色 + 补色两侧（±30°），三色一组。 */
    SplitComplementary,

    /** 四色：色环 90° 均布。 */
    Tetradic,

    /** 单色：同色相，明度与饱和度缓变，整体最克制。 */
    Monochromatic,

    /** 色相环：以基色色相为起点铺满整圈，即「彩虹」。 */
    HueRing,
}

/**
 * 从 [baseArgb] 按 [algo] 生成 [count] 个 ARGB 色（[AlertLimits.MaxPaletteColors] 内）。
 * 纯 JVM，无 Compose / android 依赖，可单测。
 *
 * 各算法都保留基色的饱和度；明度按算法在环上做梯度，保证「同源但不单调」。
 * [PaletteGenerateAlgo.HueRing] 以基色色相为起点，直接铺满 10 格。
 */
internal fun generatePalette(
    baseArgb: Int,
    algo: PaletteGenerateAlgo,
    count: Int,
): List<Int> {
    val (hue, sat, value) = argbToHsv(baseArgb)
    val n = count.coerceIn(1, AlertLimits.MaxPaletteColors)
    if (algo == PaletteGenerateAlgo.HueRing) {
        return hueRingArgb(hueOffsetDeg = hue, count = n)
    }
    return List(n) { i ->
        when (algo) {
            PaletteGenerateAlgo.Analogous -> {
                val spread = 60f // 环上最大偏移（两侧各 ±30° 附近）
                val offset = (i - (n - 1) / 2f) * (spread / maxOf(1, n - 1)) * 2f
                hsvToArgb(hue + offset, sat, value)
            }

            PaletteGenerateAlgo.Complementary -> {
                // 基色 / 补色交替；补色明度略降，避免多色平板。
                val onBase = i % 2 == 0
                val v = if (onBase) value else value * 0.78f
                hsvToArgb(hue + if (onBase) 0f else 180f, sat, v)
            }

            PaletteGenerateAlgo.Triadic -> {
                val step = (i % 3) * 120f
                val v = value * (1f - 0.06f * (i % 3))
                hsvToArgb(hue + step, sat, v)
            }

            PaletteGenerateAlgo.Shades -> {
                // 浅 → 深：明度从 1.0 线性到 0.18。
                val v = if (n == 1) value else 1f - (1f - 0.18f) * (i.toFloat() / (n - 1))
                hsvToArgb(hue, sat, v)
            }

            PaletteGenerateAlgo.SplitComplementary -> {
                val step = when (i % 3) {
                    0 -> 0f
                    1 -> 150f
                    else -> 210f
                }
                val v = value * (1f - 0.05f * (i % 3))
                hsvToArgb(hue + step, sat, v)
            }

            PaletteGenerateAlgo.Tetradic -> {
                val step = (i % 4) * 90f
                val v = value * (1f - 0.05f * (i % 4))
                hsvToArgb(hue + step, sat, v)
            }

            PaletteGenerateAlgo.Monochromatic -> {
                // 同色相：明度从基色略亮往下压，饱和度轻微回落，整体最温和。
                val t = if (n == 1) 0f else i.toFloat() / (n - 1)
                hsvToArgb(hue, sat * (1f - 0.3f * t), value * (1f - 0.6f * t))
            }

            PaletteGenerateAlgo.HueRing -> error("handled above")
        }
    }
}
