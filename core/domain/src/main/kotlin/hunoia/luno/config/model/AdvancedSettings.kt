package hunoia.luno.config.model

import androidx.annotation.Keep
import hunoia.luno.config.defaults.AdvancedSettingsDefaults.KeepAliveEnabled
import hunoia.luno.config.model.ExternalActionLinkDefaults.Enabled
import hunoia.luno.config.model.ExternalActionLinkDefaults.InlineEnabled
import hunoia.luno.config.model.appearance.UiAppearanceSettings
import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.PersistentNotificationHidingSettings
import hunoia.luno.config.model.records.LedgerBudgetSettings
import kotlinx.serialization.Serializable

/** 主页 tab：启动落点与系统返回键落点；七个一级 tab 都可选。 */
@Serializable
@Keep
enum class HomeTab {
    Home,
    Ledger,
    Todos,
    Records,
    Notes,
    ActionLibrary,
    Settings,
}

@Serializable
@Keep
data class AdvancedSettings(
    val miniWindow: MiniWindowSettings? = null,
    val keepAliveEnabled: Boolean = KeepAliveEnabled,
    /** 主页 tab：启动 App 与返回键回到的页面；两球停靠栏仍按各自组记忆，不受此值影响。 */
    val homeTab: HomeTab = HomeTab.Home,
    /** 主页底栏两组的页面编排：每组 0–3 个，默认沿用原固定分组。 */
    val homeDockTabs: HomeDockTabs = HomeDockTabs(),
    /** 主页「功能」区卡片编排：数量 / 顺序可调，默认调色板 + 到达提示动效。 */
    val homeFeatureBar: HomeFeatureBar = HomeFeatureBar(),
    /** 边缘继续滑打开页面：顶部 / 底部各可指定一个一级页，默认都不接管。 */
    val overscrollPage: OverscrollPageSettings = OverscrollPageSettings(),
    /** 识屏产物是否落系统相册；关闭时只在缓存目录留一份供分享。 */
    val screenPickSaveToGallery: Boolean = false,
    /** 固定通知隐藏：常驻 / 前台服务通知从通知栏隐藏。 */
    val persistentNotificationHiding: PersistentNotificationHidingSettings =
        PersistentNotificationHidingSettings(),
    /** 是否把 Luno 主页面 task 从最近任务隐藏；图片标注等独立页面不受影响。 */
    val hideLunoFromRecents: Boolean = true,
    /** 设置列表视觉风格：分段式（默认）/ 大卡分割线。 */
    val listStyle: ListStyle = ListStyle.Segmented,
    /** 大卡分割线风格下是否画行间分割线；分段风格无效，默认 true。 */
    val listDividerVisible: Boolean = true,
    /** 动效档位：面板 / 浮层 / 浮窗各自独立（ui-guidelines §5.1）。 */
    val motion: MotionTuningSettings = MotionTuningSettings(),
    /** 通用通知显示设置（呈现模式 + 覆盖层，见 [NotificationDisplaySettings]）。 */
    val notificationDisplay: NotificationDisplaySettings = NotificationDisplaySettings(),
    /** 用户可调外观：圆角（按组件族）/ 模糊 / 间距（ui-guidelines §2.5）。 */
    val ui: UiAppearanceSettings = UiAppearanceSettings(),
    /** 记账月度总预算（单月独立；见 [LedgerBudgetSettings]）。 */
    val ledgerBudget: LedgerBudgetSettings = LedgerBudgetSettings(),
    /** 其他应用经 `luno://action` 触发动作的许可（architecture §1.5 执行单口的外部入口）。 */
    val externalActionLink: ExternalActionLinkSettings = ExternalActionLinkSettings(),
)

object ExternalActionLinkDefaults {
    const val Enabled = false
    const val InlineEnabled = false
}

/**
 * 外部触发许可：其他应用 / 网页可经导出的 `luno://action` 入口触发动作，背后是 Shizuku shell 与无障碍，
 * 因此默认关闭；内联任意动作（`?data=`）比动作库条目更宽，需要单独打开。
 */
@Serializable
@Keep
data class ExternalActionLinkSettings(
    val enabled: Boolean = Enabled,
    val inlineEnabled: Boolean = InlineEnabled,
) {
    /** 外部入口是否放行这次请求；[inline] = 请求携带的是内联动作而非动作库条目。 */
    fun allows(inline: Boolean): Boolean = enabled && (!inline || inlineEnabled)
}
