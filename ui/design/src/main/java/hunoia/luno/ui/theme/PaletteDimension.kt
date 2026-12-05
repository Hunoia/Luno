package hunoia.luno.ui.theme

import androidx.compose.ui.unit.dp

/** 调色板编辑 / 查看页专用的尺寸 token（色点、色带、色卡）。 */

// 设置页调色板预览：色点直径与彩虹条高度。两者都不随字体缩放（纯色块/色条），是固定尺寸语义。
val PaletteDotSize = 18.dp
val PalettePreviewHeight = 24.dp

/** 调色板预览里相邻色点的间距。 */
val PaletteDotSpacing = 4.dp

/** 调色板色条内相邻色块之间的硬分段缝（与列表的 [SegmentedGap] 无关，色块边界语义）。 */
val PaletteColorGap = 2.dp

/**
 * 调色板色点的命中区（设置页「主色 seed」直选行）。
 *
 * 18dp 的可视色点套 36dp 命中区：这是 §1 第 6 条允许下调的情形（外部几何压死 —— 5 列换行、
 * 相邻命中区不重叠、色块边界可辨），低于默认 48dp 但守住 `SubMinInteractiveSize`。
 */
val PaletteDotTouchSize = 36.dp

/** 调色板编辑页的可视化色块边长与圆角条高度。同为固定尺寸色块语义，不随字体缩放。 */
val PaletteSwatchSize = 48.dp
val PaletteStripHeight = 32.dp

/** 调色板库大卡上方的完整色带高度。 */
val PaletteCardStripHeight = 104.dp

/** 调色板编辑页顶部的「整套效果」色带高度（比列表缩略条更高）。 */
val PaletteEditorStripHeight = 44.dp

/** 调色板色块下方 HEX 标签的最小行高；实际行高按 fontScale 放大，避免大字体裁切。 */
val PaletteHexLabelHeight = 16.dp

/** 查看页底部 pager 色点的命中区下限（= SubMinInteractiveSize）与可视直径。 */
val PalettePagerDotTouchSize = 36.dp
val PalettePagerDotSelectedSize = 16.dp
val PalettePagerDotSize = 10.dp

/** 查看页彩虹模式的竖向采样色带高度。 */
val PaletteRainbowStripHeight = 120.dp
