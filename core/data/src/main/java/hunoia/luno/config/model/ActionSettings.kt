package hunoia.luno.config.model.data

import androidx.annotation.Keep
import hunoia.luno.config.defaults.ActionSettingsDefaults.RecentsPickerIconSizeDp
import hunoia.luno.config.defaults.ActionSettingsDefaults.RecentsPickerSensitivityPercent
import hunoia.luno.config.defaults.ActionSettingsDefaults.VolumeScrubStepThresholdDp
import hunoia.luno.config.model.ActionPanelSettings
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.GridPanelSettings
import hunoia.luno.config.model.PanelDockSettings
import hunoia.luno.config.model.SinglePanelSettings
import hunoia.luno.config.model.appearance.PanelAppearance
import hunoia.luno.config.model.recognition.RecognitionSettings
import kotlinx.serialization.Serializable

@Serializable
@Keep
data class ActionSettings(
    val actionPanelStyle: ArcStyle = ArcStyle(),
    /**
     * 全局动作面板列表。挂在这里是为了复用既有通路到达 `:service` 运行时，
     * 见 [ActionPanel] 的类注释 —— 挪走会让面板静默失效。
     */
    val actionPanels: ActionPanelSettings = ActionPanelSettings(),
    /** 全局网格面板列表；同样必须留在本域内，否则运行时读不到。 */
    val actionGridPanels: GridPanelSettings = GridPanelSettings(),
    /**
     * 面板底栏：在面板内切换不同的网格面板 / 单功能面板。
     * 必须留在本域内（同 [actionGridPanels]），否则 `:service` 运行时读不到。
     */
    val panelDock: PanelDockSettings = PanelDockSettings(),
    /**
     * 单功能面板配置：每个支持整页的功能一块，固定由注册表决定清单。
     * 未配置的功能使用默认几何，因此这里为空时面板仍存在。
     */
    val singlePanels: SinglePanelSettings = SinglePanelSettings(),
    /**
     * 全局面板外观：网格 / 单功能面板的默认卡透明度、模糊半径与边距。
     * 单面板 `appearance == null` 时跟随这里；必须留在本域内，否则 `:service` 运行时读不到。
     */
    val panelAppearance: PanelAppearance = PanelAppearance(),
    /** 悬浮球；同样必须留在本域内，否则运行时读不到。 */
    val floatBall: FloatBallSettings = FloatBallSettings(),
    /** 最近应用黑名单：历史记录源头过滤，内置部件最近应用与动作上一个应用共用。 */
    val recentAppsBlocklist: List<String> = emptyList(),
    /**
     * 识别器：剪贴板 / 通知 / 识屏 / 情景识别 / 外部 Intent 共用的**唯一**规则表与输出配置。
     * 必须留在这个域内，否则 `:service` 运行时与识屏读不到（见 [RecognitionSettings] 的类注释）。
     */
    val recognition: RecognitionSettings = RecognitionSettings(),
    /** 手势工具全局参数：最近应用灵敏度/图标大小、滑动调音量灵敏度。 */
    val gestureTools: GestureToolsSettings = GestureToolsSettings(),
    /**
     * 应用清单是否包含「无桌面入口的系统包」——**启动器/搜索面**（快速启动面板、
     * 应用抽屉部件、快速启动部件、快速搜索）共用的全局开关；4 个应用选择列表
     * （应用选择页 / 动作选择应用tab / 最近应用黑名单 / 应用管控）各自用页内内存开关。
     * 两类独立：无界面系统组件（0 个 Activity）/ 有界面无入口系统应用（≥1 个 Activity）。
     */
    val showUILessSystemComponents: Boolean = false,
    val showNoEntrySystemApps: Boolean = false,
)

@Serializable
@Keep
data class VolumeScrubConfig(
    val stepThresholdDp: Int = VolumeScrubStepThresholdDp,
)

/** 手势工具的全局手感参数：不随单个动作保存，不同触钮共用同一套。 */
@Serializable
@Keep
data class GestureToolsSettings(
    /** 最近应用：列表外滑动灵敏度（百分比，100 = 1.0x）。 */
    val recentsSensitivityPercent: Int = RecentsPickerSensitivityPercent,
    /** 最近应用：图标边长 dp。 */
    val recentsIconSizeDp: Int = RecentsPickerIconSizeDp,
    /** 滑动调音量：每格音量对应的滑动阈值 dp。 */
    val volumeScrubStepThresholdDp: Int = VolumeScrubStepThresholdDp,
    /** 临时隐藏触发触钮的持续时长（ms）。 */
    val triggerButtonHideMs: Long = hunoia.luno.config.defaults.ActionSettingsDefaults.HideGestureButtonDelayMs,
)

@Serializable
@Keep
data class RecentsPickerConfig(
    val layout: hunoia.luno.action.model.RecentsPickerLayout =
        hunoia.luno.action.model.RecentsPickerLayout.VERTICAL,
    /** 列表外滑动灵敏度（百分比，100 = 1.0x），作用于按住触发与 overlay 空白拖动。 */
    val blankScrollSensitivityPercent: Int = RecentsPickerSensitivityPercent,
    /** 图标边长 dp。 */
    val iconSizeDp: Int = RecentsPickerIconSizeDp,
)
