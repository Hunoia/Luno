package hunoia.luno.ui.component.menu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs

/**
 * 菜单卡片相对按压点的落位（窗口坐标，px）——纯函数，JVM 单测覆盖。
 *
 * 规则（ui-guidelines §4.4.1）：
 * - 首选按压点下方：卡片上沿 = 按压 y + [gapPx]，手指落在第一项附近；
 * - 下方放不下时翻到按压点上方：卡片下沿 = 按压 y − [gapPx]；
 * - 横向以按压点为左沿，夹在 [marginPx] 内；两侧都放不下时优先保留左侧。
 *
 * 上下都放不下（卡片比可视区还高）时贴向空间更大的一侧，至少不越出屏幕。
 */
internal fun menuCardPosition(
    press: Offset,
    card: Size,
    window: Size,
    marginPx: Float,
    gapPx: Float,
): Offset {
    val maxX = (window.width - card.width - marginPx).coerceAtLeast(marginPx)
    val x = press.x.coerceIn(marginPx, maxX)
    val below = press.y + gapPx
    val above = press.y - gapPx - card.height
    val y = when {
        below + card.height <= window.height - marginPx -> below
        above >= marginPx -> above
        press.y > window.height / 2f -> (window.height - card.height - marginPx).coerceAtLeast(marginPx)
        else -> marginPx
    }
    return Offset(x, y)
}

/** 按压点命中的菜单行；坐标与 [rows] 同为窗口坐标。 */
internal fun resolveMenuRow(rows: Map<Int, Rect>, point: Offset): Int? = rows.entries.firstOrNull { it.value.contains(point) }?.key

/**
 * 打开菜单的那次按下是否已经算「滑选」：没超过 touch slop 就不是（ui-guidelines §4.4.1）。
 *
 * 为什么需要：卡片可能盖住按点（高菜单 + 中间偏下的按点，上下都放不下时只能贴边夹取）。
 * 没有这道闸门时，按住超过按压超时再抬手，会把手指底下那一项顺手选掉——用户只是想打开菜单。
 * FlClash `_pressMoved` 同款规则：打开手势本身不选任何东西。
 */
internal fun menuPressMoved(origin: Offset, point: Offset, slopPx: Float): Boolean = (point - origin).getDistance() > slopPx

/** 条目块哪一侧要和相邻高亮块合并（该侧直角）：true = 直角，false = 保留圆角。 */
internal data class MenuCornerMerge(val top: Boolean, val bottom: Boolean) {
    val any: Boolean get() = top || bottom
}

/**
 * 相邻高亮块合并（ui-guidelines §4.4.1、FlClash `listItemRadiusOf`）：
 * 上下紧贴且横向重叠的另一个高亮条目存在时，这一侧改成直角。
 *
 * 用几何相邻而不是「在列表里的位置」判定：条目顺序会随数据重排，矩形是布局结果，
 * 天然对得上，也免去维护有序 id 列表。
 */
internal fun menuCornerMerge(
    self: Rect,
    others: Map<Int, Rect>,
    selfId: Int,
    highlighted: (Int) -> Boolean,
): MenuCornerMerge {
    var top = false
    var bottom = false
    for ((id, rect) in others) {
        if (id == selfId || !highlighted(id)) continue
        if (!rect.overlapsHorizontally(self)) continue
        if (abs(rect.bottom - self.top) <= AdjacentEpsilonPx) top = true
        if (abs(rect.top - self.bottom) <= AdjacentEpsilonPx) bottom = true
    }
    return MenuCornerMerge(top = top, bottom = bottom)
}

/**
 * 相邻判定的容差（px）：同一个 Column 里相邻条目的边界是精确相等的，留半像素吸收
 * 密度取整，避免浮点误差让合并偶发失效。
 */
private const val AdjacentEpsilonPx = 0.5f

private fun Rect.overlapsHorizontally(other: Rect): Boolean = left < other.right && other.left < right
