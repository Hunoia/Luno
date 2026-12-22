package hunoia.luno.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 底部弹层 LunoSheet 的几何与手势常量。 */

/**
 * 底部弹层的两个停靠点（ui-guidelines §4.4）：先露 9/16 屏，上拉到大段 90% 屏。
 *
 * 与 FlClash `snapSheetDetents` 同档；内容比中段矮时贴着内容高停靠（两段合一），
 * 不硬撑出一片空白。
 */
const val SheetMediumFraction = 9f / 16f
const val SheetLargeFraction = 0.9f

/** 浮卡几何：medium 停靠时左右 / 底部各内缩一档，四角全圆；large 停靠通栏贴底。 */
val SheetFloatInset = 8.dp

/** 卡片顶边距状态栏的最小留白：键盘抬起、卡片上浮时也不钻到状态栏底下。 */
val SheetTopMargin = 8.dp

/**
 * 上拉越过 large 停靠点的橡皮筋（FlClash `_rubberBand` 同档）：最多拉伸 [SheetRubberBandExtent]，
 * 阻尼系数 [SheetRubberBandCoefficient]。不加的话上拉到底就是硬停，手感是死的。
 */
val SheetRubberBandExtent = 100.dp
const val SheetRubberBandCoefficient = 0.55f

/**
 * 松手收口的投影时间：按 `UIScrollView.DecelerationRate.fast` 投影 0.099s 的位置挑最近停靠点。
 * 位置阈值（「拖过一半」）在 medium ↔ large 之间要拖很久才翻段，投影则是甩一下就过去。
 */
const val SheetProjectionTime = 0.099f

/**
 * 甩动收口：朝目标方向带一点冲过停靠点（FlClash `_thrownRatio` / `_fullThrow` / `_hardestThrow`）。
 * 朝反方向的甩动直接丢掉，不反向弹。
 */
const val SheetThrownRatio = 0.8f
const val SheetFullThrow = 0.3f
const val SheetHardestThrow = 0.75f

/** 鼠标滚轮：两次事件间隔小于它算同一次滚动，一次滚动只翻一段停靠点。 */
const val SheetWheelTurnGapMillis = 500L

/** 拖拽手柄：28×4（FlClash `SheetDragHandle` 同款），上下各留 6dp 呼吸。 */
val SheetDragHandleWidth = 28.dp
val SheetDragHandleThickness = 4.dp
val SheetDragHandleTopPadding = 6.dp
val SheetDragHandleBottomPadding = 6.dp

/** Sheet 悬浮顶栏工具行高（FlClash `sheetToolbarHeight` 48 同款）。 */
val SheetTopBarHeight = 48.dp

/**
 * 内建顶栏占用的总高度：手柄（上 [SheetDragHandleTopPadding] + [SheetDragHandleThickness] +
 * 下 [SheetDragHandleBottomPadding]）+ 工具行 [SheetTopBarHeight]。
 *
 * 带内建顶栏的 sheet 由内容自己滚动，调用方要把该值计入滚动内容的 `top` padding：
 * 首项因此从顶栏下方开始，上滑后仍可从顶栏后方穿过。
 */
val SheetTopBarBlockHeight = SheetTopBarHeight + SheetDragHandleTopPadding + SheetDragHandleThickness + SheetDragHandleBottomPadding

/**
 * 带内建顶栏的 sheet 滚动内容首项让位：顶栏块高 + 页面边距。
 *
 * 用 getter 读取 [PageGutter]，用户改页面边距时立即生效。
 */
val SheetContentTopPadding: Dp get() = SheetTopBarBlockHeight + PageGutter

/**
 * Sheet 悬浮底栏外高：**比页面动作底栏矮**（页面 `ActionBarHeight` = 60）。内容高 =
 * 外高 − 2 × `TileInnerPadding`（8）＝ 36，正好是紧凑档 [SubMinInteractiveSize]。
 *
 * 底栏是卡片底部的一枚悬浮模糊胶囊（overlay，正文从底下穿过），用来放搜索框或紧凑工具动作；
 * 保存 / 确认 / 删除等页面级动作仍留在内建顶栏。
 */
val SheetBottomBarHeight = 44.dp

/** 底栏内单个动作槽边长（紧凑档 [SubMinInteractiveSize]，放得下 20dp 图标又比页面底栏矮）。 */
val SheetBottomBarItemSize = SubMinInteractiveSize

/** 底栏内图标尺寸（紧凑档 `CompactControlIconSize`）。 */
val SheetBottomBarIconSize = CompactControlIconSize

/** 底栏相邻动作槽间距。 */
val SheetBottomBarItemGap = 2.dp

/**
 * 带悬浮底栏的 sheet 滚动内容**尾部**让位：底栏高 + 页面边距（镜像 [SheetContentTopPadding]）。
 *
 * 带底栏的调用方把它计入滚动内容 `bottom` padding，末项才能滚到悬浮底栏上方、不从底下穿过时被挡。
 */
val SheetContentBottomPadding: Dp get() = SheetBottomBarHeight + PageGutter
