package hunoia.luno.ui.navigation

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

@Keep
@Serializable
data object Home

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

/** Luno 桌面图标：变体 / 名称 / 隐藏 / 长按快捷方式。 */
@Keep
@Serializable
data object LauncherIconSettings

/** 定时自动备份：开关、备份目录、执行状态、立即备份与从自动备份恢复。 */
@Keep
@Serializable
data object AutoBackupSettings

/**
 * 应用选择器（全屏页，[RecentAppsBlocklistScreen]）：从动作库 / 冻结 / 搜索引擎 /
 * 识别规则 / 触钮显隐等编辑页注入打开，读写经 [PendingAppPicker]，走统一页面切换动画。
 */
