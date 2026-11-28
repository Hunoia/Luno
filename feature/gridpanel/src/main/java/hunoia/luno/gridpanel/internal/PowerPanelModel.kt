package hunoia.luno.gridpanel.internal

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 耗电统计的一套排版预算，网格部件与单功能整页面板共用。
 *
 * 结构只有一套：**标题固定**，标题下方整块内容（摘要 → 图表 → 图例 → 构成 → 全部应用行）
 * 放进同一个滚动区。尺寸只决定「哪些区块在、图表多高、每列几个图标」，
 * 不再按可见行数切档——溢出交给滚动，4×2 / 2×2 也能滚出应用行。
 *
 * 关键约束：
 *  - 图表永远至少 [GridChartMin] / [PageChartMin]，否则曲线没有可读性；
 *  - 网格放得下「图表下限 + 两行」时给图表 `可用高 − 2 行`（上限 [GridChartMax]），
 *    放不下就整块给图表（曲线优先），行靠滚动看；
 *  - 整页图表 110–150 自适应，并保留「可用高 − 2 行」的地板，保证首屏至少两行；
 *  - 图标列只在宽 ≥ [IconsMinWidth] 时启用，2×2 只画曲线。
 *
 * @property chartColumns 时段列数；0 = 不画图标（仍画曲线）
 * @property iconsPerColumn 每列最多几个应用图标；0 = 不画
 * @property lineWidth 电量描边宽度；网格细、整页略粗
 */
internal data class PowerPanelMetrics(
    val fullPage: Boolean,
    val headerHeight: Dp,
    val summaryHeight: Dp,
    val showSummary: Boolean,
    val chartHeight: Dp,
    val lineWidth: Dp,
    val chartColumns: Int,
    val iconsPerColumn: Int,
    val iconSize: Dp,
    val showTime: Boolean,
    val showMah: Boolean,
    val showPct: Boolean,
    val showCapacity: Boolean,
    val showEstimateInHeader: Boolean,
    val showSource: Boolean,
    val showRangeLabel: Boolean,
    val showAxisLabels: Boolean,
    val showGridLines: Boolean,
    val showBreakdown: Boolean,
)

internal val PowerHeaderHeight = 36.dp
internal val PowerRowHeight = 36.dp
internal val PowerSummaryLineHeight = 18.dp
internal val PowerSectionGap = 4.dp

/** 网格图表下限：2×2 约 90dp，仍有两条可读的曲线折点。 */
private val GridChartMin = 48.dp

/** 网格图表上限：再高就把首屏应用行压没了，滚动的前提是「看得到第一屏」。 */
private val GridChartMax = 104.dp

/** 整页图表下限 / 上限。 */
private val PageChartMin = 110.dp
private val PageChartMax = 150.dp

/** 宽于该值才画时段图标列；2×2（约 130dp）不画。 */
private val IconsMinWidth = 180.dp

/** 列距：图标盒 18dp + 4dp 间隙。291dp 宽约 13 列，相邻图标只留一条缝。 */
private val ColumnPitch = 22.dp
private const val ColumnMin = 3
private const val ColumnMax = 14

private val GridIconSize = 14.dp
private val PageIconSize = 16.dp

/** 图标列上方留给曲线的高度（不画图标）。 */
private val IconTopReserve = 24.dp

/** 每列图标之间的间距。 */
private val IconGap = 2.dp

private const val GridMaxIcons = 4
private const val PageMaxIcons = 5

/** 网格从该高度起显示一行摘要。 */
private val GridSummaryMinHeight = 170.dp

/** 整页摘要高度档：两行 / 一行 / 隐藏。 */
private val PageSummaryTwoMinHeight = 400.dp
private val PageSummaryOneMinHeight = 200.dp

/** 首屏给应用行预留的高度；放不下时优先保图表。 */
private val TwoRowBudget = PowerRowHeight * 2

internal fun powerPanelMetrics(
    width: Dp,
    height: Dp,
    isGridItem: Boolean,
): PowerPanelMetrics {
    val fullPage = !isGridItem
    val iconSize = if (fullPage) PageIconSize else GridIconSize
    val maxIcons = if (fullPage) PageMaxIcons else GridMaxIcons

    val summaryHeight: Dp = if (fullPage) {
        when {
            height >= PageSummaryTwoMinHeight -> PowerSummaryLineHeight * 2
            height >= PageSummaryOneMinHeight -> PowerSummaryLineHeight
            else -> 0.dp
        }
    } else {
        // 窄格放不下「功率 + 总计 + 预计」三列，宁可不放摘要，也不让文字互相挤掉。
        if (height >= GridSummaryMinHeight && width >= 240.dp) PowerSummaryLineHeight else 0.dp
    }

    // 标题右侧的预计只在没有摘要时出现；窄格放不下「来源 + 预计」时先让来源让位。
    // 它会另起一行，所以标题预算也要多给一行，否则 4×2 的图表会被顶出视口。
    val estimateInHeader = summaryHeight <= 0.dp && width >= 240.dp
    val header = PowerHeaderHeight + (if (estimateInHeader) PowerSummaryLineHeight else 0.dp)

    // 可给内容用的高度：标题 + 标题下间距 + 摘要 + 摘要下间距。
    val contentHeight = (
        height - header - PowerSectionGap - summaryHeight -
            (if (summaryHeight > 0.dp) PowerSectionGap else 0.dp)
        ).coerceAtLeast(0.dp)

    val chartHeight: Dp = if (fullPage) {
        val preferred = (height * 0.26f).coerceIn(PageChartMin, PageChartMax)
        val maxChart = (contentHeight - TwoRowBudget).coerceAtLeast(0.dp)
        preferred
            .coerceAtMost(maxChart)
            .coerceAtLeast(minOf(PageChartMin, maxChart))
    } else {
        if (contentHeight >= GridChartMin + TwoRowBudget) {
            (contentHeight - TwoRowBudget).coerceIn(GridChartMin, GridChartMax)
        } else {
            contentHeight.coerceAtMost(GridChartMax)
        }
    }

    val iconColumns = if (width >= IconsMinWidth) {
        (width / ColumnPitch).toInt().coerceIn(ColumnMin, ColumnMax)
    } else {
        0
    }
    val iconsPerColumn = if (iconColumns == 0) {
        0
    } else {
        ((chartHeight - IconTopReserve) / (iconSize + IconGap)).toInt().coerceIn(1, maxIcons)
    }

    val showSource = width >= 170.dp && !(estimateInHeader && width < 270.dp)

    return PowerPanelMetrics(
        fullPage = fullPage,
        headerHeight = header,
        summaryHeight = summaryHeight,
        showSummary = summaryHeight > 0.dp,
        chartHeight = chartHeight,
        lineWidth = if (fullPage) 2.dp else 1.5.dp,
        chartColumns = iconColumns,
        iconsPerColumn = iconsPerColumn,
        iconSize = iconSize,
        // 行内列：时长先让位，其次 mAh；占比始终保留。
        showTime = width >= 280.dp,
        showMah = width >= 190.dp,
        showPct = true,
        showCapacity = fullPage,
        showEstimateInHeader = estimateInHeader,
        showSource = showSource,
        showRangeLabel = width >= 120.dp,
        // 轴线 / 参考线只在整页且图表足够高时出现；网格里它们会挤掉曲线本身。
        showAxisLabels = fullPage && chartHeight >= 100.dp,
        showGridLines = fullPage && chartHeight >= 120.dp,
        showBreakdown = fullPage,
    )
}
