package hunoia.luno.config.model

import hunoia.luno.config.model.alert.AlertLimits
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 图片量化后的候选色：`population` = 该色在采样中出现的像素数（AndroidX `Palette` 的 swatch 口径）。
 *
 * 纯 JVM，不依赖 android；解码与量化在 bridge，排序 / 去重 / 过滤在这里，方便单测。
 */
data class ExtractedSwatch(
    val argb: Int,
    val population: Int,
)

/**
 * 自动取色排序：面积降序 → 去近色（CIE Lab ΔE）→ 滤近黑 / 近白 → 截 [max]。
 *
 * 过滤有回退：纯黑 / 纯白照片若因极端色被滤空，退回未过滤候选，保证「取色整趟不至于白跑」。
 * 去重保留 population 更大的那个；结果顺序仍是主色在前。
 */
fun rankExtractedSwatches(
    swatches: List<ExtractedSwatch>,
    max: Int = AlertLimits.MaxPaletteColors,
): List<Int> {
    if (swatches.isEmpty()) return emptyList()
    val limit = max.coerceAtLeast(1)
    val ordered = swatches
        .filter { ((it.argb ushr 24) and 0xFF) > 0 }
        .sortedByDescending { it.population }
        .distinctBy { it.argb }
    if (ordered.isEmpty()) return emptyList()

    val notExtreme = ordered.filter { swatch ->
        val luminance = relativeLuminance(swatch.argb)
        luminance in ExtremeDark..ExtremeLight
    }
    val candidates = if (notExtreme.size >= 2) notExtreme else ordered

    val chosen = ArrayList<Int>(limit)
    val labs = ArrayList<Lab>(limit)
    for (swatch in candidates) {
        val lab = argbToLab(swatch.argb)
        if (labs.none { deltaE(it, lab) < DuplicateDeltaE }) {
            chosen += swatch.argb
            labs += lab
            if (chosen.size >= limit) break
        }
    }
    return chosen
}

/** 近黑 / 近白的相对亮度边界（sRGB 相对亮度，0..1）。 */
private const val ExtremeDark = 0.035
private const val ExtremeLight = 0.955

/** 两个颜色视为「同一主色」的 Lab ΔE76 阈值；低于它只保留面积更大的一个。 */
private const val DuplicateDeltaE = 7.5

internal data class Lab(val l: Double, val a: Double, val b: Double)

/** sRGB 相对亮度（与 Compose `Color.luminance()` 同口径）。 */
fun relativeLuminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val v = ((argb ushr shift) and 0xFF) / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** ARGB → CIE Lab（D65），只用于颜色差异比较，不参与渲染。 */
internal fun argbToLab(argb: Int): Lab {
    fun linear(shift: Int): Double {
        val v = ((argb ushr shift) and 0xFF) / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    val r = linear(16)
    val g = linear(8)
    val b = linear(0)
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    val y = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 1.00000
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883

    fun f(t: Double): Double = if (t > 0.008856) t.pow(1.0 / 3.0) else (7.787 * t + 16.0 / 116.0)
    val fx = f(x)
    val fy = f(y)
    val fz = f(z)
    return Lab(
        l = 116.0 * fy - 16.0,
        a = 500.0 * (fx - fy),
        b = 200.0 * (fy - fz),
    )
}

private fun deltaE(a: Lab, b: Lab): Double {
    val dl = a.l - b.l
    val da = a.a - b.a
    val db = a.b - b.b
    return sqrt(dl * dl + da * da + db * db)
}
