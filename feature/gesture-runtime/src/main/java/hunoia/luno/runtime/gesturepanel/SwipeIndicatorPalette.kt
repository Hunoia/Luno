package hunoia.luno.runtime.gesturepanel

import androidx.compose.ui.graphics.Color
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.paletteById

/**
 * 预设级调色板 → 绘制色（ARGB）。
 *
 * 缺失、空色表、透明占位都返回空表，调用方回退到 [hunoia.luno.config.model.IndicatorPreset]
 * 的颜色快照。
 */
internal fun AlertPalette?.indicatorColorArgb(): List<Int> {
    if (this == null) return emptyList()
    return colors.filter { it != 0 }
}

internal fun AlertLibrary.indicatorPaletteArgb(paletteId: String?): List<Int> = paletteById(paletteId).indicatorColorArgb()

internal fun List<Int>.toIndicatorColors(): List<Color> = map { Color(it) }
