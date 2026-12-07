package hunoia.luno.ui.navigation

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

@Keep
@Serializable
data object Home

/** 屏幕识别设置页：全屏长按识屏与幽灵卡参数。 */
@Keep
@Serializable
data object ScreenPickSettings

/** 模型管理页：OCR 模型的下载 / 识别档位切换 / 删除。 */
@Keep
@Serializable
data object ModelSettings

@Keep
@Serializable
data object RecentAppsBlocklist

/** 动作小设置聚合页：最近应用 + 手势工具（后续动作小设置并入）。 */
@Keep
@Serializable
data object RecentsGestureSettings

/** 识别器设置（输入 → 规则 → 输出的唯一入口，取代旧的链接分发页）。 */
@Keep
@Serializable
data object RecognitionRules

/** 识别规则编辑页；ruleId 空 = 新增，[pattern] 非空 = 预填匹配串（识屏「新建规则」）。 */
@Keep
@Serializable
data class RecognitionRuleEdit(
    val ruleId: String = "",
    val pattern: String = "",
)

/** 授权总览：每项一行的状态 + 跳系统设置 + 单项授权，顶部一键补齐。 */
@Keep
@Serializable
data object PrivilegedPermissions

/** 无障碍管理：列出设备上全部已安装无障碍服务并就地启停（含本服务状态卡）。 */
@Keep
@Serializable
data object AccessibilityManager

/** 固定通知隐藏：Luno 常驻通知与通知栏里其他应用的常驻通知。 */
@Keep
@Serializable
data object PersistentNotificationSettings

/** 通知：通用呈现模式（标准 / 实时 / 超级岛）、岛细节与权限状态。 */
@Keep
@Serializable
data object NotificationSettings

/** 编辑一条通知预设：`id` = [hunoia.luno.config.model.notification.NotificationPreset.id]。 */
@Keep
@Serializable
data class NotificationPresetEditor(val id: String = "")

/** 状态栏图标隐藏：读写 `Settings.Secure.icon_blacklist`。 */
@Keep
@Serializable
data object StatusBarIconSettings

@Keep
@Serializable
data object NotificationBlocklist

/** 情景识别黑/白名单（应用多选，复用 [RecentAppsBlocklist] 的编辑页交互）。 */
@Keep
@Serializable
data object SceneRecognizeList

@Keep
@Serializable
data object ActionPanelList

@Keep
@Serializable
data class ActionPanelEdit(
    val panelId: String,
)

/** 网格面板属性编辑（名称/列数/宽高比）；项在面板内编辑。 */
@Keep
@Serializable
data class GridPanelEdit(
    val panelId: String,
)

/** 单功能面板设置：widgetId 固定，决定是哪块功能面板。 */
@Keep
@Serializable
data class SinglePanelEdit(
    val widgetId: String,
)

/** 习惯编辑；habitId 空 = 新增。 */
@Keep
@Serializable
data class HabitEdit(
    val habitId: String = "",
)

/** 习惯列表整页：记录中心「查看全部」的落点（习惯不再占一级 tab）。 */
@Keep
@Serializable
data object HabitList

/** 习惯详情：近 30 天补卡 / 改历史 + 90 天热力图（与设置分开）。 */
@Keep
@Serializable
data class HabitDetail(
    val habitId: String = "",
)

/** 待办设置：推迟时长 / 已完成保留 / 清空。 */
@Keep
@Serializable
data object TodoSettings

/** 趋势详情；[openRecord] = 进页即弹快速记录（部件主体 / 提醒通知）。 */
@Keep
@Serializable
data class TrendDetail(
    val metricId: String = "",
    val openRecord: Boolean = false,
)

/** 趋势指标编辑；metricId 空 = 新增。 */
@Keep
@Serializable
data class TrendEdit(
    val metricId: String = "",
)

/** 批量记录：一屏填多个指标，一次保存。 */
@Keep
@Serializable
data object TrendBatchRecord

/** 多指标/字段对比：归一化叠加 + 相关性。 */
@Keep
@Serializable
data object TrendCompare

/** 资产页：净资产 + 账户余额。 */
@Keep
@Serializable
data object LedgerAssets

/** 记账分类管理：分类（支出 / 收入）与账户三组，删除走归档。 */
@Keep
@Serializable
data object LedgerCategories

/** 记账统计详情；month 为 `yyyy-MM`，空 = 当前月。 */
@Keep
@Serializable
data class LedgerStats(
    val month: String = "",
)

/** 账户详情：余额 / 本月收支 / 流水 / 调整余额。 */
@Keep
@Serializable
data class LedgerAccountDetail(
    val accountId: String,
)

/** 笔记编辑页；noteId 空 = 新建。 */
@Keep
@Serializable
data class NoteEdit(
    val noteId: String = "",
)

/** 归档笔记页：只读列表 + 逐条恢复。 */
@Keep
@Serializable
data object NotesArchive

@Keep
@Serializable
data object SearchEngineSettings

/** 引擎编辑页（引擎设置页的下级页）；engineId 空 = 新增。 */
@Keep
@Serializable
data class SearchEngineEdit(
    val engineId: String = "",
)

/** 搜索内容源与来源标识设置（引擎设置页的子页）。 */
@Keep
@Serializable
data object SearchSourceSettings

/**
 * 小窗设置列表：跟随触发位置与固定位置入口。
 */
@Keep
@Serializable
data object MiniWindowSettings

/**
 * 小窗位置/大小调整页。独立页面而非全屏 overlay：纯配置任务，不需看见真实屏幕，
 * 页内画示意图即可（见 ui/settings/action/MiniWindowAdjustScreen.kt）。
 */
@Keep
@Serializable
data object MiniWindowAdjust

/** 指针设置页（起始位置 / 移动手感 / 光标外观）。 */
@Keep
@Serializable
data object PointerSettings

/** 动态快捷方式导入页：临时默认桌面 → 读取 pin → 切回。 */
@Keep
@Serializable
data object DynamicShortcutSettings

/** 外观设置页：列表风格与面板 / 浮层 / 浮窗动效档位。 */
@Keep
@Serializable
data object AppearanceSettings

/** 主页底栏编排：左组 / 中组各 0–3 个一级页，组内拖拽排序。 */
@Keep
@Serializable
data object HomeDockSettings

/** 主页「功能」区编排：选择 / 排序要展示的功能卡片。 */
@Keep
@Serializable
data object HomeFeatureSettings

/** 边缘继续滑打开页面：每个一级页各配一对上下目标。 */
@Keep
@Serializable
data object OverscrollPageSettings

/** 应用图标包：全局选一个已安装图标包 + 单 App 覆盖。 */
@Keep
@Serializable
data object AppIconPackSettings

/** Luno 桌面图标：变体 / 名称 / 隐藏 / 长按快捷方式。 */
@Keep
@Serializable
data object LauncherIconSettings

/** 指针位置调整页：[follow] 为 true 编辑跟随偏移，否则编辑初始落点。 */
@Keep
@Serializable
data class PointerAdjust(
    val follow: Boolean,
)

@Keep
@Serializable
data object FloatBallEdit

/**
 * 悬浮球判定区（拖入彩蛋）位置/大小调整页：与 [MiniWindowAdjust] 同一套
 * 全屏调整画布（ui/settings/action/DropZoneAdjustScreen.kt）。
 */
@Keep
@Serializable
data object FloatBallDropZoneAdjust

/** 通知胶囊独立设置页（与悬浮球/建议胶囊并列）。 */
@Keep
@Serializable
data object FloatBallNotificationCapsule

/** 结果胶囊独立设置页（外观 / 队列 + 跳分发规则）。 */
@Keep
@Serializable
data object FloatBallResultCapsule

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

/** 运行日志：开关、最近日志预览、清空与导出。 */
@Keep
@Serializable
data object LogSettings

/** 定时自动备份：开关、备份目录、执行状态、立即备份与从自动备份恢复。 */
@Keep
@Serializable
data object AutoBackupSettings

/** 应用冻结管理页：冻结 / 解冻、一键名单与批量操作。 */
@Keep
@Serializable
data object AppControl

/**
 * 应用选择器（全屏页，[RecentAppsBlocklistScreen]）：从动作库 / 冻结 / 搜索引擎 /
 * 识别规则 / 触钮显隐等编辑页注入打开，读写经 [PendingAppPicker]，走统一页面切换动画。
 */
@Keep
@Serializable
data object AppPicker

/** 剪贴板管理页：历史 / 固定 / 批量 / 导入导出 / 记录设置。 */
@Keep
@Serializable
data object Clipboard

/** 触钮显隐场景列表。 */
@Keep
@Serializable
data object ButtonVisibility

/** 触钮显隐场景编辑页；[profileId] = `new` 表示新建。 */
@Keep
@Serializable
data class ButtonVisibilityEdit(
    val profileId: String,
)

@Keep
@Serializable
data class ActionLibraryEdit(
    val entryId: String,
    val typeId: String? = null,
)

const val ACTION_LIBRARY_ENTRY_ID = hunoia.luno.actions.library.ACTION_LIBRARY_NEW_ENTRY_ID
