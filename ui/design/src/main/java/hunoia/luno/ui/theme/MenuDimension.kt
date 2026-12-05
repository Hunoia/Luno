package hunoia.luno.ui.theme

import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.theme.UiAppearance

/** 下拉 / 长按菜单 LunoDropdownMenu 的尺寸与手势常量。 */

/**
 * 下拉 / 长按菜单的最大高度：内容超过时菜单内滚动，不为放下更多项而无限加高
 * （ui-guidelines §4.4.1）。
 */
val MenuMaxHeight = 420.dp

/**
 * 下拉菜单的最小 / 最大宽度：短标签也保持可扫读的卡片宽度，长标签在 [MenuMaxWidth]
 * 内截断（ui-guidelines §4.4.1，与 FlClash `menuMinWidth / menuMaxWidth` 同档）。
 */
val MenuMinWidth = 160.dp
val MenuMaxWidth = 280.dp

/**
 * 菜单卡片内衬：条目块距卡片边的距离。选中 / 按下块内缩一档，形成「卡片里一张块」的
 * 同心几何（条目圆角 = 卡片圆角 − 本值，见 [MenuInnerShape]）。
 */
val MenuItemInset = 8.dp

/**
 * 菜单条目内距：左右对称 16dp（与 FlClash `contentPadding` 同档）。
 *
 * 早期版本给「有 trailing」的条目收一档到 8dp，结果同一菜单里选中行和未选中行的右内距
 * 不一样、对勾贴边——条目块的高亮宽度必须一眼同样宽，特例作废。
 */
val MenuItemHorizontalPadding = 16.dp
val MenuItemVerticalPadding = 12.dp

/** 图标边长与图标↔文案 / 文案↔对勾的间距（左右同一条，不另开 trailing 特例）。 */
val MenuItemIconSize = 20.dp
val MenuItemIconGap = 12.dp

/** 菜单锚点与卡片之间的间隙：按压点 / 行尾到卡片边缘的呼吸空间。 */
val MenuAnchorGap = 4.dp

/** 菜单卡片与屏幕边缘的留白：靠边时不贴死（与 FlClash `_screenMargin` 同档）。 */
val MenuScreenMargin = 16.dp

/**
 * 按下即开的按压超时（ms）：这段时间内滑动超过 touch slop 就交给列表滚动，不展开菜单。
 *
 * 为什么需要它：设置行在 `LazyColumn` 里，按下即展开会抢走「从这一行起手滚动」的手势；
 * 100ms 内抬手仍按点按展开（FlClash `kPressTimeout` 同档）。
 */
const val MenuPressTimeoutMillis = 100L

/** 菜单项与 sheet 按钮（48dp 族）。 */
val MenuShape: Shape = DelegatingShape(ShapeRole.Menu)

/** 菜单选中块：菜单圆角 − 8dp（同心，§4.1）。 */
val MenuInnerShape: Shape = DelegatingShape(ShapeRole.MenuInner)
val ExtraLargeShape: Shape = DelegatingShape(ShapeRole.Sheet)
// 底部弹层的形状不再是单一 token：底角随停靠进度插值、按浮起进度收放，
// 一律走 `UiAppearance.sheetShape(bottomProgress)`（§4.4），这里不再导出静态 `SheetTopShape`。
