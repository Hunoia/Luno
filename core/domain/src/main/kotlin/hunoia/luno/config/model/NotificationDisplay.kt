package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 通知呈现模式（通用通知设置）。
 *
 * - [STANDARD]：普通通知，全设备可用。
 * - [LIVE]：Android 16+ promotedOngoing（Live Update / 状态栏胶囊）；
 *   HyperOS 4 上即系统渲染的岛。权限或系统不支持时回退 [STANDARD]。
 * - [ISLAND]：小米超级岛，`miui.focus.param`（FocusTemplate V3）+ XMSF 鉴权绕过。
 *   探测或发布失败回退 [LIVE]（满足 Android 16+ promoted 条件时）否则 [STANDARD]。
 *   非 Xiaomi 设备可选但运行时回退。
 */
@Keep
enum class NotificationMode {
    STANDARD,
    LIVE,
    ISLAND,
    ;

    companion object {
        val DEFAULT = STANDARD
    }
}

/**
 * 受通用通知设置管理的通知类型（封闭枚举）。
 *
 * **加类型时回归 `NotificationDisplaySettingsTest`**：默认重要级、设置页标签都要补齐。
 * 枚举本身可以安全追加（旧数据里没有该键，落默认），删值会让旧配置整域重置。
 */
@Keep
enum class NotificationKind {
    HABIT,
    TODO,
    BACKUP,
    RECOGNITION,
    TREND,
    INCIDENT,
    ;

    /**
     * 该类型的默认通道重要级（[NotificationStyle.channel] 没显式指定时用它）。
     *
     * 提醒类（习惯 / 待办 / 识别）需要 heads-up 与岛悬浮，用 HIGH；
     * 一次性事件（备份 / 趋势 / 故障）用 DEFAULT，避免打扰。
     */
    val defaultImportance: NotificationChannelImportance
        get() = when (this) {
            HABIT, TODO, RECOGNITION -> NotificationChannelImportance.HIGH
            BACKUP, TREND, INCIDENT -> NotificationChannelImportance.DEFAULT
        }
}

/** 通道重要级档位；映射到 `NotificationManager.IMPORTANCE_*` 由 `:capability:notify` 做。 */
@Keep
enum class NotificationChannelImportance { HIGH, DEFAULT, LOW }

/**
 * 系统 Toast 提示的呈现方式（通用通知设置，全局）。
 *
 * - [TOAST]：保持系统 Toast（默认，浮层文本几秒自关）。
 * - [STANDARD] / [LIVE] / [ISLAND]：用对应通知方式呈现（见 [NotificationMode]）。
 * - [CAPSULE]：岛胶囊不展开、几秒自关（不可展开胶囊岛，同系统切换静音时的胶囊）。
 *   岛 / 胶囊依赖焦点通知能力，失败按 LIVE → STANDARD 回退。
 *
 * Toast **不是** [NotificationKind]：它没有通道、不参与按类型覆盖，只借用通知的呈现机制。
 */
@Keep
enum class ToastPresentation {
    TOAST,
    STANDARD,
    LIVE,
    ISLAND,
    CAPSULE,
    ;

    companion object {
        val DEFAULT = TOAST
    }
}

/**
 * Toast 提示（动作执行等非页面操作）的岛 / 胶囊样式：**独立于 [NotificationStyle] 全局样式、
 * 可配置**。选岛 / 胶囊呈现时，岛展开停留 / 外发光 / 保留通知栏 / 拖拽分享 / 胶囊长度走这里，
 * 不跟全局通知样式（toast 是即时反馈，样式不该被长期通知带偏）。
 *
 * 默认值 = 迁移前 [ConfigurableToastPresenter] 硬编码的行为，升级后未改过设置的用户零感知。
 *
 * **即时反馈不变量不在此模型、由呈现器固定**：`autoExpand`（岛展开、胶囊不展开，是岛 / 胶囊
 * 的模式语义）、`timeoutSeconds`（3s 自动收起）、通道（HIGH 静音，悬浮态要高重要级但即时
 * 反馈不打扰）——这些不开放配置，故模型里不存（避免出现「存了但不生效」的死字段）。
 *
 * 呈现方式（系统 Toast / 标准 / 实时 / 岛 / 胶囊）由 [NotificationDisplaySettings.toastPresentation]
 * 决定，可被识别规则「直接提示方式」按规则覆盖；无论来自全局还是规则覆盖，岛 / 胶囊样式都读这里。
 */
@Serializable
@Keep
data class ToastPromptStyle(
    /** 岛细节：仅 ISLAND 呈现时生效（CAPSULE 不展开，展开秒数无意义）。 */
    val island: NotificationIslandStyle = NotificationIslandStyle(
        autoExpand = true,
        expandSeconds = DEFAULT_EXPAND_SECONDS,
        keepShadeNotification = true,
    ),
    /** 胶囊 / 状态栏短文案上限（字符数）；仅 CAPSULE 呈现时生效。 */
    val capsuleMaxChars: Int = DEFAULT_CAPSULE_MAX_CHARS,
) {
    companion object {
        /** toast 岛展开停留默认 3 秒：即时反馈，比长期通知（5s）短。 */
        const val DEFAULT_EXPAND_SECONDS = 3

        /** toast 胶囊默认上限 20 字：即时反馈比状态栏常驻（8 字）宽。 */
        const val DEFAULT_CAPSULE_MAX_CHARS = 20
    }
}

/**
 * 超级岛细节（全局一份，按 [NotificationKind] 可整块覆盖）。
 *
 * 默认值 = 迁移前各通知器硬编码的行为，升级后未改过设置的用户零感知。
 */
@Serializable
@Keep
data class NotificationIslandStyle(
    /** 首发自动展开大岛。一次性（`ongoing=false`）通知不支持展开，门面会强制关掉。 */
    val autoExpand: Boolean = false,
    /** 首帧展开后大岛停留秒数（`param_island.expandedTime`）。 */
    val expandSeconds: Int = DEFAULT_EXPAND_SECONDS,
    /**
     * 发布焦点通知时切断 XMSF 网络的时长（毫秒）：让 SystemUI 的鉴权失败放行。
     * 太短会在鉴权回包前恢复 → 岛被撤回；太长只是白等（断网期间只影响 XMSF）。
     */
    val disconnectMs: Int = DEFAULT_DISCONNECT_MS,
    /** 外发光（`param_v2.outEffectSrc = outer_glow`）。 */
    val outerGlow: Boolean = false,
    /** 同时保留通知栏条目（`isShowNotification`）；关掉就只有岛。 */
    val keepShadeNotification: Boolean = true,
    /** 长按岛卡片可拖拽分享（`param_island.shareData`）。 */
    val dragShare: Boolean = false,
    /** 岛超时秒数；0 = 不设超时（跟随通知 ongoing 语义）。 */
    val timeoutSeconds: Int = 0,
) {
    companion object {
        /** 与 LinkGo / InstallerX 默认一致：展开 5 秒后收回胶囊。 */
        const val DEFAULT_EXPAND_SECONDS = 5

        /** 断网时长默认 100ms（LinkGo 的 BLIND_WINDOW_MS）。 */
        const val DEFAULT_DISCONNECT_MS = 100

        /** 断网时长可选档位（毫秒）。 */
        val DISCONNECT_MS_OPTIONS = listOf(100, 150, 200, 300)

        /** 大岛停留可选档位（秒）。 */
        val EXPAND_SECONDS_OPTIONS = listOf(3, 5, 10)

        /** 岛超时可选档位（秒）：不限 / 5 分钟 / 30 分钟 / 1 小时。 */
        val TIMEOUT_SECONDS_OPTIONS = listOf(0, 300, 1800, 3600)
    }
}

/**
 * 通道行为（重要级 / 声音 / 震动）。
 *
 * Android 的通道行为**创建后不可变**：只对新建通道生效，已有通道需用户在系统里改
 * （或卸载重装）。null = 用该类型的默认值（重要级见 [NotificationKind.defaultImportance]，
 * 声音 / 震动默认开）。
 */
@Serializable
@Keep
data class NotificationChannelStyle(
    val importance: NotificationChannelImportance? = null,
    val sound: Boolean? = null,
    val vibration: Boolean? = null,
)

/**
 * 某个通知类型的完整呈现样式（全局默认 + 按类型覆盖后的结果）。
 *
 * 模板字段为空 = 用调用方给的直给文案；非空则按占位表渲染（未知占位原样保留）。
 * 图标为 null = 默认 Luno 单色图标；[icon] 非空时 [iconPath] 是保存时落盘的 PNG
 * （路径失效自动回退默认图标）。
 */
@Serializable
@Keep
data class NotificationStyle(
    val mode: NotificationMode = NotificationMode.DEFAULT,
    val island: NotificationIslandStyle = NotificationIslandStyle(),
    val channel: NotificationChannelStyle = NotificationChannelStyle(),
    val icon: String? = null,
    val iconPath: String? = null,
    val titleTemplate: String = "",
    val textTemplate: String = "",
    val capsuleTemplate: String = "",
    /** 胶囊 / 状态栏短文案上限（字符数）；0 = 不截断。 */
    val capsuleMaxChars: Int = DEFAULT_CAPSULE_MAX_CHARS,
) {
    companion object {
        /** HyperOS 实测胶囊超过约 8 字会被系统裁掉，先自行收敛。 */
        const val DEFAULT_CAPSULE_MAX_CHARS = 8

        /** 胶囊截断可选档位（字符）；0 = 不截断。 */
        val CAPSULE_MAX_CHARS_OPTIONS = listOf(4, 6, 8, 10, 12, 0)
    }
}

/**
 * 按类型覆盖项：**null = 继承全局**，空串 = 显式回退（模板 / 图标）。
 *
 * [island] / [channel] 是整块替换而不是字段级合并：改一项时其余项取该块的默认值，
 * 避免「只改了外发光，展开时长被 null 吃掉」这种半继承的歧义。
 */
@Serializable
@Keep
data class NotificationStyleOverride(
    val mode: NotificationMode? = null,
    val island: NotificationIslandStyle? = null,
    val channel: NotificationChannelStyle? = null,
    /** null = 继承全局图标；`""` = 显式用默认 Luno 图标。 */
    val icon: String? = null,
    val iconPath: String? = null,
    val titleTemplate: String? = null,
    val textTemplate: String? = null,
    val capsuleTemplate: String? = null,
    val capsuleMaxChars: Int? = null,
)

/**
 * 通用通知显示设置（D11：不做旧配置兼容，字段重排即迁移到默认值）。
 *
 * 结构 = 全局 [global] + 按 [NotificationKind] 的稀疏 [overrides] + Toast 的单列设置。
 * 所有通知都经过 `:capability:notify` 的统一门面，门面只读这里，调用方不各自解析设置。
 */
@Serializable
@Keep
data class NotificationDisplaySettings(
    val global: NotificationStyle = NotificationStyle(),
    val overrides: Map<NotificationKind, NotificationStyleOverride> = emptyMap(),
    /** 系统 Toast 提示的呈现方式（全局）；默认保持系统 Toast。 */
    val toastPresentation: ToastPresentation = ToastPresentation.DEFAULT,
    /**
     * Toast 提示的岛 / 胶囊样式（独立于 [global]，可配置）：选岛 / 胶囊呈现时生效。
     * 仅作用于动作执行等非页面操作提示，页面操作恒系统 Toast 不经此设置。
     */
    val toastStyle: ToastPromptStyle = ToastPromptStyle(),
    /**
     * 进度类通知（点了会更新进度的，如习惯「+1」）点击后自动移除整条通知的延时（秒）。
     * 0 = 不移除（可继续点）。到点前再点一次会重置计时；达标立即移除。
     */
    val progressDismissSeconds: Int = DEFAULT_PROGRESS_DISMISS_SECONDS,
) {
    /** [kind] 的最终生效样式：覆盖项优先，缺省继承全局。 */
    fun styleFor(kind: NotificationKind): NotificationStyle {
        val override = overrides[kind] ?: return global
        val base = global
        val iconInherited = override.icon == null
        return NotificationStyle(
            mode = override.mode ?: base.mode,
            island = override.island ?: base.island,
            channel = override.channel ?: base.channel,
            icon = if (iconInherited) base.icon else override.icon,
            iconPath = if (iconInherited) base.iconPath else override.iconPath,
            titleTemplate = override.titleTemplate ?: base.titleTemplate,
            textTemplate = override.textTemplate ?: base.textTemplate,
            capsuleTemplate = override.capsuleTemplate ?: base.capsuleTemplate,
            capsuleMaxChars = override.capsuleMaxChars ?: base.capsuleMaxChars,
        )
    }

    /** [kind] 的通道重要级：显式设置优先，否则用类型默认。 */
    fun importanceFor(kind: NotificationKind): NotificationChannelImportance = styleFor(kind).channel.importance ?: kind.defaultImportance

    /** 是否有任何类型（全局或覆盖）会用到超级岛 —— 决定启动时要不要做鉴权预热。 */
    fun usesIsland(): Boolean = global.mode == NotificationMode.ISLAND ||
        overrides.values.any { it.mode == NotificationMode.ISLAND }

    companion object {
        /** 进度类通知点击后的自动移除延时默认 30 秒：够看清进度、也够补点。 */
        const val DEFAULT_PROGRESS_DISMISS_SECONDS = 30

        /** 自动移除延时可选档位（秒）；0 = 不移除。 */
        val PROGRESS_DISMISS_SECONDS_OPTIONS = listOf(0, 10, 30, 60, 120)
    }
}
