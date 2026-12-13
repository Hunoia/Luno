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

/** 动作小设置聚合页：最近应用 + 手势工具（后续动作小设置并入）。 */
@Keep
@Serializable
data object RecentsGestureSettings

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

/** 运行日志：开关、最近日志预览、清空与导出。 */
@Keep
@Serializable
data object LogSettings

/** 定时自动备份：开关、备份目录、执行状态、立即备份与从自动备份恢复。 */
@Keep
@Serializable
data object AutoBackupSettings

/**
 * 应用选择器（全屏页，[RecentAppsBlocklistScreen]）：从动作库 / 冻结 / 搜索引擎 /
 * 识别规则 / 触钮显隐等编辑页注入打开，读写经 [PendingAppPicker]，走统一页面切换动画。
 */
