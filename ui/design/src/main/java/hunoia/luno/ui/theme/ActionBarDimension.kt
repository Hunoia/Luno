package hunoia.luno.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 动作底栏几何（ui-guidelines §4.2「动作底栏」）。
 *
 * 单独成文件而不是并进 `Dimension.kt`：这一组是**纯尺寸**，被 [hunoia.luno.ui.component.FloatingBarLayout]
 * 的纯函数与 JVM 单测直接引用；`Dimension.kt` 的类初始化会连带加载形状库（Java 21 编译、
 * 单测 JVM 是 17，见 `DockDimension.kt` 的说明）。混在一起会让动作底栏几何无法在宿主 JVM 上测试。
 *
 * 取值与主页三球停靠栏同源（`ActionBarHeight` = `DockCapsuleHeight`、`ActionBarItemSize` =
 * `DockTabHeight`、`ActionBarItemGap` = `DockGap`），单测锁定这组相等，防止两边漂移。
 */

/** 动作底栏胶囊外高：与主页导航球 / 停靠栏胶囊同高，单动作时胶囊 60×60 正方形。 */
val ActionBarHeight = 60.dp

/** 动作槽位边长：胶囊外高减上下各 `TileInnerPadding` 4。 */
val ActionBarItemSize = 52.dp

/** 相邻动作槽位之间的间距：与停靠栏槽间距同档。 */
val ActionBarItemGap = 6.dp
