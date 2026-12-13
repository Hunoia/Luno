package hunoia.luno.runtime.floatball.alert

/**
 * 舞台层的锚点几何：胶囊收起圆的屏幕绝对坐标。
 *
 * [capsulePx] 是胶囊收起态直径（通知胶囊自己的 `rowHeightDp`，不是悬浮球尺寸）；
 * 涟漪从屏幕中心起播时传 0（没有起始半径）。
 *
 * 由渲染引擎与宿主（`AlertStageWindow` / `MomentLocalHost`）共用，故放在引擎模块并设为 public；
 * 宿主模块 `:feature:floatball` 依赖本模块取得该类型。
 */
data class AlertAnchor(
    val centerX: Float,
    val centerY: Float,
    val capsulePx: Int,
)
