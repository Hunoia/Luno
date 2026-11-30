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
 * Toast **不是** [NotificationKind]：它不参与按类型引用，只借用通知的呈现机制（读自己的预设）。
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
 * 超级岛细节（属于预设的一部分，见 [NotificationPreset]）。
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
    /**
     * 收起态浮岛版式（`param_island.bigIslandArea` 的左右图文块）。
     *
     * 收起态（图标 + 文字那条浮岛）由 `imageTextInfoLeft/Right` 的槽位决定；
     * 展开后的大卡另由 [card] 的主卡组件渲染。两者互不覆盖。
     */
    val layout: IslandLayout = IslandLayout(),
    /** 展开大岛卡片的排版（图标位置 / 文本行来源 / 分割线 / 底部提示）；默认 = 现状。 */
    val card: IslandCard = IslandCard(),
    /** 岛内进度条（`param_v2.progressInfo`）；默认跟随通知进度。 */
    val progress: IslandProgressStyle = IslandProgressStyle(),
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
 * 收起态浮岛版式（FocusTemplate `param_island.bigIslandArea` 的槽位组装）。
 *
 * **两态分开**：收起态浮岛（图标 + 文字那条）由 `imageTextInfoLeft` / `imageTextInfoRight`
 * 两个图文块决定；展开后的大卡由 `param_v2.iconTextInfo` / `baseInfo` 决定（见 [IslandCard]）。
 * 收起态改这里，展开态改 [IslandCard]，互不覆盖。
 *
 * - [IslandLayoutSlot.ICON]：只放图标（`picInfo`）。
 * - [IslandLayoutSlot.ICON_TEXT]：图标 + 文本同块（文本紧贴图标）。
 * - [IslandLayoutSlot.TEXT]：只放文本（`textInfo`）。
 * - [IslandLayoutSlot.NONE]：整块省略。
 *
 * 默认值 = 现状（左图标 / 右文本、主行胶囊摘要、无副行），升级零感知。
 * 文本行来源由 [IslandTextSource] 决定（胶囊摘要 / 通知标题 / 正文）。
 * 最小化小胶囊（`smallIslandArea`）协议上只有图标槽，不在版式内。
 */
@Serializable
@Keep
data class IslandLayout(
    /** 左块内容；默认纯图标（现状）。 */
    val left: IslandLayoutSlot = IslandLayoutSlot.ICON,
    /** 右块内容；默认文本（现状）。右块只有「纯文本 / 图标 / 空」，没有图标+文本。 */
    val right: IslandLayoutSlot = IslandLayoutSlot.TEXT,
    /** 主行（`textInfo.title`）文本来源；默认胶囊摘要（现状）。 */
    val titleSource: IslandTextSource = IslandTextSource.CAPSULE,
    /** 副行（`textInfo.content`）文本来源；默认无（现状，单行）。 */
    val subtitleSource: IslandTextSource = IslandTextSource.NONE,
) {
    companion object {
        /** 现状版式：与旧 payload 等价，发布器无需特殊分支。 */
        val DEFAULT = IslandLayout()

        /** 左块可选档（设置页下拉顺序）：图标 / 图标+文本 / 文本 / 空。 */
        val LEFT_SLOT_OPTIONS = listOf(
            IslandLayoutSlot.ICON,
            IslandLayoutSlot.ICON_TEXT,
            IslandLayoutSlot.TEXT,
            IslandLayoutSlot.NONE,
        )

        /** 右块可选档：纯文本 / 图标 / 空（右块的「图标+文本」协议上不生效，不暴露）。 */
        val RIGHT_SLOT_OPTIONS = listOf(
            IslandLayoutSlot.TEXT,
            IslandLayoutSlot.ICON,
            IslandLayoutSlot.NONE,
        )

        /** 主行来源可选档：不含「无」——主行选空会回退胶囊摘要，是死选项。 */
        val TITLE_SOURCE_OPTIONS = listOf(
            IslandTextSource.CAPSULE,
            IslandTextSource.TITLE,
            IslandTextSource.TEXT,
        )

        /** 副行来源可选档：「无」= 保持单行。 */
        val SUBTITLE_SOURCE_OPTIONS = listOf(
            IslandTextSource.CAPSULE,
            IslandTextSource.TITLE,
            IslandTextSource.TEXT,
            IslandTextSource.NONE,
        )
    }
}

/** 收起态浮岛图文块（`imageTextInfoLeft` / `imageTextInfoRight`）的槽位内容。 */
@Serializable
@Keep
enum class IslandLayoutSlot {
    /** 只放图标。 */
    ICON,

    /** 图标 + 文本同块（文本紧贴图标）。 */
    ICON_TEXT,

    /** 只放文本。 */
    TEXT,

    /** 整块省略。 */
    NONE,
}

/**
 * 展开大岛卡片的排版。**两态分开（2026-12，HyperOS 4 / Android 17）**：
 *
 * - 展开态正文由主卡组件渲染：`iconTextInfo`（左图标 + 标题 + 正文）或 `baseInfo`
 *   （标题 / 正文 + 右侧功能图标）；收起态浮岛另由 `bigIslandArea` 的左右图文块渲染
 *   （见 [IslandLayout]），本模型只管展开态。
 * - `baseInfo` 额外提供副行 + `picFunction`（右侧功能图标）+ `showDivider`（分割线），
 *   `hintInfo` 提供卡片底部提示行（`type:1` 显示次要文本）。
 *
 * 默认值 = 迁移前的 `iconTextInfo` 单卡（左图标 / 标题 / 正文），升级零感知。
 */
@Serializable
@Keep
data class IslandCard(
    /**
     * 图标位置：左（应用图标，`iconTextInfo.animIconInfo`）/ 右（功能图标，
     * `baseInfo.picFunction`）/ 无（纯文本卡，`baseInfo` 不带图标）。
     *
     * 文本始终紧贴图标（`iconTextInfo` 与 `baseInfo` 都是「图标 + 文本」的主卡组件）；
     * 收起态最小胶囊只有图标，文字位置由 SystemUI 决定，不在本模型内。
     */
    val icon: IslandCardIcon = IslandCardIcon.LEFT,
    /** 主行（标题行）文本来源；默认通知标题。 */
    val titleSource: IslandTextSource = IslandTextSource.TITLE,
    /** 副行文本来源；[IslandTextSource.NONE] = 卡内单行。 */
    val subtitleSource: IslandTextSource = IslandTextSource.TEXT,
    /** 副行与底部提示之间画分割线（`baseInfo.showDivider`）。 */
    val divider: Boolean = false,
    /** 卡片底部提示文案（`hintInfo.title`，如「点击结束」）；空 = 不显示提示行。 */
    val hint: String = "",
) {
    companion object {
        /** 现状排版：左图标 + 标题 + 正文。 */
        val DEFAULT = IslandCard()

        /** 图标位置可选档（设置页下拉顺序）。 */
        val ICON_OPTIONS = listOf(IslandCardIcon.LEFT, IslandCardIcon.RIGHT, IslandCardIcon.NONE)

        /** 主行来源可选档：不含「无」——主行选空会回退胶囊摘要，是死选项。 */
        val TITLE_SOURCE_OPTIONS = listOf(
            IslandTextSource.TITLE,
            IslandTextSource.TEXT,
            IslandTextSource.CAPSULE,
        )

        /** 副行来源可选档：「无」= 保持单行（唯一有意义的空档）。 */
        val SUBTITLE_SOURCE_OPTIONS = listOf(
            IslandTextSource.TITLE,
            IslandTextSource.TEXT,
            IslandTextSource.CAPSULE,
            IslandTextSource.NONE,
        )
    }
}

/** 卡片图标槽：左（应用图标）/ 右（功能图标）/ 无（纯文本）。 */
@Serializable
@Keep
enum class IslandCardIcon {
    LEFT,
    RIGHT,
    NONE,
}

/** 大岛文本行（主行 / 副行）的内容来源。 */
@Serializable
@Keep
enum class IslandTextSource {
    /** 胶囊摘要（`capsuleText`，已套模板与长度截断）。 */
    CAPSULE,

    /** 通知标题（模板渲染后）。 */
    TITLE,

    /** 通知正文（模板渲染后，长文本自行单行化）。 */
    TEXT,

    /** 不显示（仅副行有意义）。 */
    NONE,
}

/**
 * 岛内进度条（`param_v2.progressInfo`，渲染在卡片内的一条横条）。
 *
 * 2026-12 真机（HyperOS 4）：只有**顶层** `progressInfo` 会渲染；挂在 `bigIslandArea`
 * 下的 `progressTextInfo` / `multiProgressInfo` 都不出。与底部提示同时配置时提示行被挤掉。
 */
@Serializable
@Keep
data class IslandProgressStyle(
    /** 显示策略：跟随通知进度 / 固定百分比 / 不显示。 */
    val mode: IslandProgressMode = IslandProgressMode.FOLLOW,
    /** [IslandProgressMode.FIXED] 下显示的百分比（0..100）。 */
    val fixedPercent: Int = 50,
) {
    companion object {
        /** 固定进度可选档位（百分数）。 */
        val FIXED_PERCENT_OPTIONS = listOf(10, 25, 50, 75, 100)
    }
}

/** 岛内进度条显示策略。 */
@Serializable
@Keep
enum class IslandProgressMode {
    /** 通知带进度（`NotificationSpec.progress`）时画，否则不画。 */
    FOLLOW,

    /** 始终画 [IslandProgressStyle.fixedPercent]，忽略通知进度。 */
    FIXED,

    /** 从不画。 */
    OFF,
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
 * 一份完整的呈现样式（模式 / 岛 / 通道 / 图标 / 模板 / 胶囊），是预设的载荷。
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
    /**
     * 强调色（ARGB）；null = 跟随调用方（如习惯色）。
     *
     * 真机只染 `colorTitle` / `highlightColor`（标题与高亮），**不改岛背景**——
     * `bgInfo.colorBg` 在 HyperOS 4 上不生效，故不进模型。
     */
    val accentColor: Int? = null,
) {
    companion object {
        /** HyperOS 实测胶囊超过约 8 字会被系统裁掉，先自行收敛。 */
        const val DEFAULT_CAPSULE_MAX_CHARS = 8

        /** 胶囊截断可选档位（字符）；0 = 不截断。 */
        val CAPSULE_MAX_CHARS_OPTIONS = listOf(4, 6, 8, 10, 12, 0)
    }
}

/**
 * 一条通知预设：**完整**的一份呈现样式（模式 / 岛 / 通道 / 图标 / 模板 / 胶囊长度）。
 *
 * 预设是样式的唯一存放处：全局、各通知类型、Toast 都只引用预设 id，不各自存样式。
 * 改样式只能改预设（默认预设除外——它是 [NotificationDisplaySettings.DEFAULT_PRESET_ID]，
 * 可编辑但不可删除，删别的预设时引用回退到它）。
 */
@Serializable
@Keep
data class NotificationPreset(
    val id: String,
    val name: String,
    val style: NotificationStyle = NotificationStyle(),
)

/**
 * 通用通知显示设置（D11：不做旧配置兼容，字段重排即迁移到默认值）。
 *
 * 结构 = 预设库 [presets] + 引用（全局 / 按 [NotificationKind] / Toast）+ Toast 呈现方式。
 * 所有通知都经过 `:capability:notify` 的统一门面，门面只读这里，调用方不各自解析设置。
 *
 * **引用语义**：类型引用为空 = 跟随全局；引用一个已删除的 id = 回退默认预设（读时兜底，
 * 不要求写入方清理）。默认预设恒存在，因此 [styleFor] 永远有结果。
 */
@Serializable
@Keep
data class NotificationDisplaySettings(
    val presets: List<NotificationPreset> =
        listOf(NotificationPreset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME)),
    /** 全局预设 id（未单独指定类型的通知都走它）。 */
    val globalPresetId: String = DEFAULT_PRESET_ID,
    /** 按类型的预设引用；缺键 = 跟随全局。 */
    val kindPresetIds: Map<NotificationKind, String> = emptyMap(),
    /** Toast 提示引用的预设（岛 / 胶囊呈现时读它的岛样式与胶囊长度）。 */
    val toastPresetId: String = DEFAULT_PRESET_ID,
    /** 系统 Toast 提示的呈现方式（全局）；默认保持系统 Toast。 */
    val toastPresentation: ToastPresentation = ToastPresentation.DEFAULT,
    /**
     * Toast 走岛 / 胶囊呈现时的胶囊短文案上限（字符数）。
     *
     * 与长期通知的 [NotificationStyle.capsuleMaxChars]（默认 8）分开：Toast 是一句话提示，
     * 8 字会被裁得看不懂，默认放宽到 20。0 = 不截断。
     */
    val toastCapsuleMaxChars: Int = DEFAULT_TOAST_CAPSULE_MAX_CHARS,
    /**
     * 进度类通知（点了会更新进度的，如习惯「+1」）点击后自动移除整条通知的延时（秒）。
     * 0 = 不移除（可继续点）。到点前再点一次会重置计时；达标立即移除。
     */
    val progressDismissSeconds: Int = DEFAULT_PROGRESS_DISMISS_SECONDS,
) {
    /** 按 id 找预设；不存在返回 null。 */
    fun preset(id: String): NotificationPreset? = presets.firstOrNull { it.id == id }

    /** 按 id 取预设；缺失 / 已删除回退默认预设（默认预设总在）。 */
    fun effectivePreset(id: String): NotificationPreset = preset(id)
        ?: preset(DEFAULT_PRESET_ID)
        ?: presets.firstOrNull()
        ?: NotificationPreset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME)

    /** [kind] 的最终生效样式：类型引用 → 全局 → 默认。 */
    fun styleFor(kind: NotificationKind): NotificationStyle = effectivePreset(kindPresetIds[kind] ?: globalPresetId).style

    /** Toast 的生效样式（呈现方式在 [toastPresentation]，样式仍读预设）。 */
    fun toastStyle(): NotificationStyle = effectivePreset(toastPresetId).style

    /** [kind] 的通道重要级：显式设置优先，否则用类型默认。 */
    fun importanceFor(kind: NotificationKind): NotificationChannelImportance = styleFor(kind).channel.importance ?: kind.defaultImportance

    /** 是否有任何被引用的预设会用到超级岛 —— 决定启动时要不要做鉴权预热。 */
    fun usesIsland(): Boolean {
        val referenced = buildSet {
            add(globalPresetId)
            addAll(kindPresetIds.values)
            // Toast 的呈现方式可被识别规则按规则覆盖成岛，故 Toast 预设一律计入。
            add(toastPresetId)
        }
        return referenced.any { effectivePreset(it).style.mode == NotificationMode.ISLAND }
    }

    /** 改某条预设的样式（唯一修改入口）。 */
    fun updatePresetStyle(
        id: String,
        transform: (NotificationStyle) -> NotificationStyle,
    ): NotificationDisplaySettings = copy(
        presets = presets.map { if (it.id == id) it.copy(style = transform(it.style)) else it },
    )

    /** 重命名预设；空名保留原名（设置页允许输入中间态）。 */
    fun renamePreset(id: String, name: String): NotificationDisplaySettings = copy(
        presets = presets.map {
            if (it.id == id && name.isNotBlank()) it.copy(name = name) else it
        },
    )

    /** 追加预设（id 重复时替换）。 */
    fun addPreset(preset: NotificationPreset): NotificationDisplaySettings = copy(
        presets = presets.filterNot { it.id == preset.id } + preset,
    )

    /** 另存为副本：复制 [id] 的样式到 [newId]（新预设插在末尾，不改引用）。 */
    fun duplicatePreset(id: String, newId: String, name: String): NotificationDisplaySettings {
        val source = effectivePreset(id)
        return addPreset(NotificationPreset(id = newId, name = name, style = source.style))
    }

    /** 删除预设：默认预设不可删；引用它的位置回退默认。 */
    fun deletePreset(id: String): NotificationDisplaySettings {
        if (id == DEFAULT_PRESET_ID) return this
        return copy(
            presets = presets.filterNot { it.id == id },
            globalPresetId = if (globalPresetId == id) DEFAULT_PRESET_ID else globalPresetId,
            kindPresetIds = kindPresetIds.mapValues { (_, presetId) ->
                if (presetId == id) DEFAULT_PRESET_ID else presetId
            },
            toastPresetId = if (toastPresetId == id) DEFAULT_PRESET_ID else toastPresetId,
        )
    }

    /** 给某个通知类型指定预设；`null` = 跟随全局。 */
    fun assignPreset(kind: NotificationKind, presetId: String?): NotificationDisplaySettings = copy(
        kindPresetIds = if (presetId == null) {
            kindPresetIds - kind
        } else {
            kindPresetIds + (kind to presetId)
        },
    )

    companion object {
        /** 默认预设 id：恒存在、不可删除，未配置时所有通知都用它。 */
        const val DEFAULT_PRESET_ID = "default"

        /** 默认预设显示名。 */
        const val DEFAULT_PRESET_NAME = "默认"

        /** 进度类通知点击后的自动移除延时默认 30 秒：够看清进度、也够补点。 */
        const val DEFAULT_PROGRESS_DISMISS_SECONDS = 30

        /** Toast 胶囊默认放宽到 20 字（一句话提示）。 */
        const val DEFAULT_TOAST_CAPSULE_MAX_CHARS = 20

        /** Toast 胶囊截断可选档位（字符）；0 = 不截断。 */
        val TOAST_CAPSULE_MAX_CHARS_OPTIONS = listOf(12, 16, 20, 24, 28, 0)

        /** 自动移除延时可选档位（秒）；0 = 不移除。 */
        val PROGRESS_DISMISS_SECONDS_OPTIONS = listOf(0, 10, 30, 60, 120)
    }
}
