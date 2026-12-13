package hunoia.luno.home

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 主页：一级 tab 外壳（首页 / 记录 / 动作库 / 设置）。 */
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

/** Luno 桌面图标：变体 / 名称 / 隐藏 / 长按快捷方式（页面实现仍在 `:app`）。 */
@Keep
@Serializable
data object LauncherIconSettings
