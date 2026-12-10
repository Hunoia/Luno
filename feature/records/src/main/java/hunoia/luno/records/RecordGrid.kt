package hunoia.luno.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.theme.ListSpacing

/**
 * 记录中心 / 习惯详情共用的两列卡网格：最后一行不足列数时补等宽空位，单卡不会被拉成整行。
 * 卡间距走 [ListSpacing]；行内各卡顶部对齐、高度随内容。
 */
@Composable
internal fun <T> RecordTileGrid(
    items: List<T>,
    columns: Int,
    modifier: Modifier = Modifier,
    tile: @Composable (T, Modifier) -> Unit,
) {
    if (items.isEmpty()) return
    val safeColumns = columns.coerceAtLeast(1)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        items.chunked(safeColumns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                verticalAlignment = Alignment.Top,
            ) {
                rowItems.forEach { item ->
                    tile(item, Modifier.weight(1f))
                }
                repeat(safeColumns - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 两张不同内容的卡组成的条：常规字号并排，大字号纵向堆叠。
 * 用于记账 / 笔记这种「同组但组件类型不同」的聚合卡（[RecordTileGrid] 只管同类型列表）。
 */
@Composable
internal fun RecordTilePair(
    columns: Int,
    modifier: Modifier = Modifier,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (columns >= 2) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = Alignment.Top,
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    }
}

/**
 * 记录中心方形卡的列数判据：常规两列，大字号单列。
 *
 * 两列卡在 360dp 屏上单卡约 160dp；`fontScale` 到 1.5 后标题 / 提醒 / 点阵已经换行拥挤，
 * 直接降成整行。判据只有这一处（`RecordGridTest`）。
 */
internal fun recordGridColumns(fontScale: Float): Int = if (fontScale >= RecordGridMinFontScale) 1 else 2

/** 大字号切单列的阈值：1.4 仍两列（开发机字号），1.5 起单列。 */
internal const val RecordGridMinFontScale = 1.5f

/** 方形卡的最小高：两列时撑出「卡片」体量，内容再高由内容自己决定，不锁死 1:1。 */
internal val RecordTileMinHeight = 104.dp

/** 习惯卡只留名称 + 打卡圆，比通用方形卡略矮，但保留卡片体量。 */
internal val RecordHabitTileMinHeight = 88.dp

/** 详情页统计小卡的最小高：两列并排时四张卡高度一致。 */
internal val RecordStatTileMinHeight = 84.dp
