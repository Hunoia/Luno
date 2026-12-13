package hunoia.luno.alert

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 到达提示 / 动效设置的路由：由 `:feature:alert` 声明。
 *
 * 这些页面的「身份」与「实现」同属一个模块，`:app` 不再持有它们的路由类型。
 */

/** 通知胶囊独立设置页（与悬浮球/建议胶囊并列）。 */
@Keep
@Serializable
data object FloatBallNotificationCapsule

/** 到达提示·动效设置页（开关 / 单选预设 / 强度速度 / 行为）。 */
@Keep
@Serializable
data object FloatBallAlert

/** 动作动效：每种动作 / 每个动作库条目绑一份预设，执行成功后播。 */
@Keep
@Serializable
data object FloatBallActionAlert

/** 锁屏动画：执行锁屏前先播预设，播完再锁屏。 */
@Keep
@Serializable
data object FloatBallLockAlert

/** 触钮动画：预设动效绑定 + 滑动指示；可带 buttonId 定位。 */
@Keep
@Serializable
data class FloatBallButtonAlert(
    val buttonId: String? = null,
)

/** 到达提示·预设库（设置页根目录独立入口）：素材 / 组合 / 导入导出。 */
@Keep
@Serializable
data object FloatBallAlertPresetLibrary

/** 预设编辑器：结构（名称 / 调色板 / 层列表）。 */
@Keep
@Serializable
data class FloatBallAlertPresetEditor(
    val presetId: String,
)

/** 单层编辑器：全参数。 */
@Keep
@Serializable
data class FloatBallAlertLayerEditor(
    val presetId: String,
    val layerId: String,
)

/** 添加层：空白层（Cover 只属于锁屏页，不在这里列）。 */
@Keep
@Serializable
data class FloatBallAlertLayerAdd(
    val presetId: String,
)

/** 到达提示·动效独立黑名单（不复用通知胶囊黑名单）。 */
@Keep
@Serializable
data object FloatBallAlertBlocklist

/** 到达提示·调色板管理页（内置只读 / 自定义可编辑）。 */
@Keep
@Serializable
data object FloatBallAlertPaletteManager

/** 到达提示·调色板编辑页（自定义）：按 [paletteId] 编辑。 */
@Keep
@Serializable
data class FloatBallAlertPaletteEdit(
    val paletteId: String,
)

/** 到达提示·调色板查看页：整套 / 单色 pager。 */
@Keep
@Serializable
data class FloatBallAlertPaletteView(
    val paletteId: String,
)
