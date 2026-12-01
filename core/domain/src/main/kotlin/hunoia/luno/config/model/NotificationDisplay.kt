package hunoia.luno.config.model

import androidx.annotation.Keep
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationVisibility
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
 * - [TOAST]：3 秒浮层提示（固定走 Toast 通道、静默、不进通知栏常驻）。
 *   任意类型都可以选；[NotificationKind.PROMPT] 默认就用它。
 */
@Keep
enum class NotificationMode {
    STANDARD,
    LIVE,
    ISLAND,
    TOAST,
    ;

    companion object {
        val DEFAULT = STANDARD
    }
}

/**
 * 受通用通知设置管理的通知类型（封闭枚举）。
 *
 * 类型按「用户能否分别调呈现 / 通道」收敛为 4 个：
 * - [REMINDER]：记录提醒（习惯 / 待办 / 趋势共用一份预设与一个通道）；
 * - [SYSTEM]：系统事件（自动备份失败 / 运行故障共用）；
 * - [RECOGNITION]：识别规则通知；
 * - [PROMPT]：动作执行等非页面操作的短提示（默认预设呈现方式是 [NotificationMode.TOAST]）。
 *
 * **Toast 是呈现方式，不是类型**。
 *
 * **加类型时回归 `NotificationDisplaySettingsTest`**：默认重要级、设置页标签都要补齐。
 * 枚举本身可以安全追加（旧数据里没有该键，落默认），删值会让旧配置整域重置。
 */
@Keep
enum class NotificationKind {
    REMINDER,
    SYSTEM,
    RECOGNITION,
    PROMPT,
    ;

    /**
     * 该类型的默认通道重要级（通道注册表用它）。
     *
     * 记录提醒 / 识别提醒 / 动作执行提示需要 heads-up / 岛悬浮，用 HIGH；
     * 系统事件用 DEFAULT，避免打扰。
     */
    val defaultImportance: NotificationChannelImportance
        get() = when (this) {
            REMINDER, RECOGNITION, PROMPT -> NotificationChannelImportance.HIGH
            SYSTEM -> NotificationChannelImportance.DEFAULT
        }

    /** 该类型未显式设置胶囊长度时的默认值；动作执行提示是一句话，放宽到 20 字。 */
    val defaultCapsuleMaxChars: Int
        get() = if (this == PROMPT) {
            PROMPT_DEFAULT_CAPSULE_MAX_CHARS
        } else {
            NotificationStyle.DEFAULT_CAPSULE_MAX_CHARS
        }

    /** 该类型未显式设置通道行为时的默认提示音；动作执行提示默认静音。 */
    val defaultSound: Boolean
        get() = this != PROMPT

    /** 该类型未显式设置通道行为时的默认震动；动作执行提示默认不震。 */
    val defaultVibration: Boolean
        get() = this != PROMPT

    companion object {
        /** 动作执行提示默认胶囊长度：一句话提示按 8 字裁会只剩半句。 */
        const val PROMPT_DEFAULT_CAPSULE_MAX_CHARS = 20
    }
}

/** 通道重要级档位；映射到 `NotificationManager.IMPORTANCE_*` 由 `:capability:notify` 做。 */
@Keep
enum class NotificationChannelImportance { HIGH, DEFAULT, LOW }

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
    /**
     * 实验：收起态最上方 ticker 的文案模板；空 = 用胶囊摘要。
     * 占位表与标题 / 正文相同（调用方没提供的 token 被隐藏）。
     */
    val tickerTemplate: String = "",
    /** 息屏文案模板（`param_v2.aodTitle`）；空 = 不显示息屏文案。 */
    val aodTitleTemplate: String = "",
    /** 实验：`islandProperty` 覆盖；默认按「有按钮 = 2 / 无按钮 = 1」自动。 */
    val islandProperty: IslandPropertyMode = IslandPropertyMode.AUTO,
    /** 实验：`updatable`；关掉后 SystemUI 会把焦点通知当一次性事件，点击即收走。 */
    val updatable: Boolean = true,
    /** 最小化小岛（`smallIslandArea`）：右侧可加文字 / 图标。 */
    val smallArea: IslandSmallArea = IslandSmallArea(),
    /** 实验：`islandOrder`。 */
    val islandOrder: Boolean = false,
    /** 实验：`maxSize`。 */
    val maxSize: Boolean = false,
    /** 实验：`dismissIsland`。 */
    val dismissIsland: Boolean = false,
    /** 实验：`needCloseAnimation`（默认 true）。 */
    val needCloseAnimation: Boolean = true,
    /** 图标动效（`picInfo.loop / autoplay / number`）。 */
    val logoAnim: IslandLogoAnim = IslandLogoAnim(),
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
    /** 前置小标题（`textInfo.frontTitle`）；空 = 不写。 */
    val frontTitle: String = "",
    /** 主文本使用强调色高亮（`textInfo.showHighlightColor`）。 */
    val highlightColor: Boolean = false,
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

/** 岛 `islandProperty` 的取值：1 = 纯信息，2 = 带操作按钮。 */
@Serializable
@Keep
enum class IslandPropertyMode {
    /** 有动作 = 2，无动作 = 1。 */
    AUTO,
    INFO,
    ACTION,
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
    /** 主行与副行之间画分割线（`baseInfo.showDivider`）。 */
    val divider: Boolean = false,
    /** 副行与底部提示之间再画一条分割线（`baseInfo.showContentDivider`）；依赖 [divider]。 */
    val contentDivider: Boolean = true,
    /** 主行文字色（`colorTitle`）；null = 跟随强调色 / 系统默认。 */
    val titleColor: Int? = null,
    /** 副行文字色（`colorContent`）；null = 系统默认。 */
    val contentColor: Int? = null,
    /** 窄体字（收起态 `textInfo.narrowFont`）；长文本更紧凑。 */
    val narrowFont: Boolean = false,
    /** 卡片底部提示文案（`hintInfo.title`，如「点击结束」）；空 = 不显示提示行。 */
    val hint: String = "",
    /**
     * 提示行副标题（`hintInfo.subTitle`）：非空时提示行切成「圆头图文按钮」组件
     * （标题 + 副标题两行），与标签组件互斥。
     */
    val hintSubtitle: String = "",
    /**
     * 提示行「前置文本」1（`hintInfo.content`）：组件 2 里显示在主标题前的小标题；
     * 组件 1（标签）里是标签文字——留空则用动作标题。
     */
    val hintContent: String = "",
    /** 提示行「前置文本」2（`hintInfo.subContent`）：组件 2 里副标题前的小标题。 */
    val hintSubContent: String = "",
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
 * 通知栏外观（标准 / 实时 / 岛的通知栏条目共用）。
 *
 * null = 跟随调用方（业务语义）；非空 = 用户显式覆盖。**角标不在这里**：它是通道属性，
 * 创建后不可变，归 `:capability:notify` 的通道注册表。
 */
@Serializable
@Keep
data class NotificationShadeStyle(
    /** 用预设 / 调用方图标作为大图标。 */
    val largeIcon: Boolean = false,
    /** 通知栏强调色（`setColor`）；null = 不染。 */
    val color: Int? = null,
    /** 显示时间戳。 */
    val showTimestamp: Boolean = true,
    /** 锁屏可见性；null = 跟随调用方。 */
    val visibility: NotificationVisibility? = null,
    /** 系统分类；null = 跟随调用方。 */
    val category: NotificationCategory? = null,
    /** 点击通知主体是否响应；关掉 = 去掉 contentIntent。 */
    val openOnClick: Boolean = true,
    /** 强制静默（不响铃 / 震动）；null = 跟随调用方。 */
    val silent: Boolean? = null,
    /** 仅提醒一次（同 id 更新不再响）。 */
    val alertOnce: Boolean = false,
)

/** 最小化小岛（`param_island.smallIslandArea`）的右侧块。 */
@Serializable
@Keep
data class IslandSmallArea(
    /** 右侧文字来源；[IslandTextSource.NONE] = 只有图标（现状）。 */
    val titleSource: IslandTextSource = IslandTextSource.NONE,
    /** 右侧是否带图标（`picInfo{type:4}`）。 */
    val showIcon: Boolean = false,
) {
    companion object {
        val TITLE_OPTIONS = listOf(
            IslandTextSource.NONE,
            IslandTextSource.CAPSULE,
            IslandTextSource.TITLE,
            IslandTextSource.TEXT,
        )
    }
}

/** 图标动效（`picInfo`）：循环 / 自动播放 / 帧数。 */
@Serializable
@Keep
data class IslandLogoAnim(
    val loop: Boolean = false,
    val autoplay: Boolean = false,
    /** 帧数；0 = 不写。 */
    val frames: Int = 0,
)

/** 实时活动（Android 16+ promotedOngoing）专属外观。 */
@Serializable
@Keep
data class NotificationLiveStyle(
    /** 显示计时器（`setUsesChronometer`）；从投递时刻开始。 */
    val chronometer: Boolean = false,
    /** 倒计时到超时（仅在 `chronometer=true` 且设置了超时时生效）。 */
    val countDown: Boolean = false,
    /**
     * 状态栏 / 灵动胶囊的短文案（`android.shortCriticalText`）模板；空 = 用胶囊文案。
     * 占位与标题 / 正文同表。
     */
    val shortCriticalTextTemplate: String = "",
)

/**
 * 按钮的预设级策略：**呈现与槽位全在这里**，调用方只给动作语义。
 *
 * 固定两个槽位（岛 / 通知栏都最多 2 个按钮），每个槽位从「调用方第 1/2 个动作」或
 * 「预设动作 1/2」里取一个来源，因此显隐、排序、样式、图标、文案模板、收起行为都由
 * 预设决定。默认槽位 = 调用方原顺序（无底色）。
 */
@Serializable
@Keep
data class NotificationActionStyle(
    /** 动作没有声明 `collapseOnClick`、槽位也没指定时的默认值。 */
    val defaultCollapseOnClick: Boolean = true,
    /** 两个槽位（不足/多余都按 2 截断）；空 = 不显示按钮。 */
    val slots: List<NotificationActionSlot> = DEFAULT_SLOTS,
    /** 预设自带动作（关闭通知 / 收起岛），供槽位引用；最多 2 个。 */
    val presetActions: List<PresetAction> = emptyList(),
) {
    companion object {
        /** 通知栏与岛最多都只放 2 个按钮。 */
        const val MAX_SLOTS = 2

        /** 预设自带动作上限。 */
        const val MAX_PRESET_ACTIONS = 2

        /** 默认槽位：调用方第 1 / 第 2 个，都不加实底（样式只在预设里显式开）。 */
        val DEFAULT_SLOTS: List<NotificationActionSlot> = listOf(
            NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST),
            NotificationActionSlot(source = NotificationActionSource.CALLER_SECOND),
        )
    }
}

/** 胶囊按钮的呈现样式；颜色只对超级岛生效，通知栏只换图标 / 文案。 */
@Serializable
@Keep
enum class NotificationActionButtonStyle {
    /** 无底色文字。 */
    PLAIN,

    /** 无底色 + 自定义文字色。 */
    TEXT_COLOR,

    /** 实底 + 固定系统蓝 / 白字。 */
    FILLED_SYSTEM,

    /** 实底，底色跟随通知强调色（习惯色），文字按对比度自动黑 / 白。 */
    FILLED_ACCENT,

    /** 实底 + 自定义底色 / 文字色。 */
    FILLED_CUSTOM,
}

/** 按钮槽位的来源。 */
@Serializable
@Keep
enum class NotificationActionSource {
    /** 调用方声明的第 1 个动作。 */
    CALLER_FIRST,

    /** 调用方声明的第 2 个动作。 */
    CALLER_SECOND,

    /** 预设动作 1（关闭通知 / 收起岛）。 */
    PRESET_FIRST,

    /** 预设动作 2。 */
    PRESET_SECOND,
}

/** 一个按钮槽位的呈现配置。 */
@Serializable
@Keep
data class NotificationActionSlot(
    /** 该槽位显示哪个动作。 */
    val source: NotificationActionSource = NotificationActionSource.CALLER_FIRST,
    /**
     * 动作放在岛的哪一行：整行按钮（[NotificationActionPlace.ROW]）或底部提示行的图文标签
     * （[NotificationActionPlace.HINT]）。提示行只能放一个动作，多个 HINT 槽位只取第一个。
     */
    val place: NotificationActionPlace = NotificationActionPlace.ROW,
    /** 关闭后该槽位不占位（后面的槽位顺位上移）。 */
    val visible: Boolean = true,
    /** 按钮样式；颜色只对超级岛生效，通知栏按钮只有图标与文案。 */
    val buttonStyle: NotificationActionButtonStyle = NotificationActionButtonStyle.PLAIN,
    /** [NotificationActionButtonStyle.FILLED_CUSTOM] 的底色（ARGB）；null = 系统蓝。 */
    val backgroundColor: Int? = null,
    /** [NotificationActionButtonStyle.TEXT_COLOR] / [NotificationActionButtonStyle.FILLED_CUSTOM] 的文字色；null = 自动。 */
    val textColor: Int? = null,
    /** 按钮图标 PNG；null = 用来源动作自己的图标。 */
    val iconPath: String? = null,
    /** 按钮文案模板；空 = 用来源动作的文案。占位由调用方声明，没提供的不渲染。 */
    val titleTemplate: String = "",
    /**
     * 点击后是否收起岛：`null` = 跟随动作自身语义（再回退
     * [NotificationActionStyle.defaultCollapseOnClick]）。系统动作形态下不生效。
     */
    val collapseOnClick: Boolean? = null,
)

/**
 * 预设自带的按钮动作：**只做通知本地动作**，不绑定动作库。
 *
 * - [PresetActionKind.DISMISS]：撤掉这条通知；
 * - [PresetActionKind.COLLAPSE]：只收起岛（`clickWithCollapse`），通知留在通知栏。
 */
@Serializable
@Keep
data class PresetAction(
    val title: String = "",
    val iconPath: String? = null,
    val kind: PresetActionKind = PresetActionKind.DISMISS,
)

/** 预设动作放在岛的哪一行。 */
@Serializable
@Keep
enum class NotificationActionPlace {
    /** `textButton` 整行按钮（默认）。 */
    ROW,

    /**
     * 底部提示行的图文标签（`hintInfo`）：不占整行，和提示文字并排；
     * 无法自定义底色（真机验证 `colorContentBg` / `actionBgColor` 均不生效）。
     */
    HINT,
}

/** 预设动作能做的事；扩展时同步设置页的选项文案与 [resolveActions]。 */
@Serializable
@Keep
enum class PresetActionKind {
    /** 关闭通知。 */
    DISMISS,

    /** 收起岛，通知留在通知栏。 */
    COLLAPSE,
}

/** 预设槽位解析后的一条按钮（门面据此渲染，不再回看调用方顺序）。 */
data class ResolvedNotificationAction(
    val action: NotificationActionSpec,
    /** 预设槽位的按钮样式。 */
    val buttonStyle: NotificationActionButtonStyle,
    /** 自定义底色（仅 FILLED_CUSTOM 读）。 */
    val backgroundColor: Int?,
    /** 自定义文字色（TEXT_COLOR / FILLED_CUSTOM 读）。 */
    val textColor: Int?,
    /** 预设槽位的文案模板；空 = 用 [action] 的文案。 */
    val titleTemplate: String,
    /** 预设槽位覆盖后的图标；null = 用动作自带图标。 */
    val iconPath: String?,
    /** 预设槽位强制的收起行为；null = 跟随动作语义。 */
    val collapseOnClick: Boolean?,
    /** 该动作放在整行还是底部提示行。 */
    val place: NotificationActionPlace,
)

/**
 * 按预设槽位解析最终按钮列表：可见槽位 → 取来源 → 丢弃缺失来源 → 同来源去重 → 截断到 2 个。
 *
 * 纯函数，不碰模板渲染（文案模板要用调用方的占位表，由门面渲染）。
 */
fun NotificationActionStyle.resolveActions(
    callerActions: List<NotificationActionSpec>,
): List<ResolvedNotificationAction> {
    val presetSpecs = presetActions.take(NotificationActionStyle.MAX_PRESET_ACTIONS).mapIndexed { index, preset ->
        NotificationActionSpec(
            key = "preset_$index",
            title = preset.title,
            target = when (preset.kind) {
                PresetActionKind.DISMISS -> NotificationActionTarget.Dismiss
                PresetActionKind.COLLAPSE -> NotificationActionTarget.Collapse
            },
            iconPath = preset.iconPath,
            // 「收起岛」靠 SystemUI 收尾：动作本身是空操作，必须让它收起。
            collapseOnClick = if (preset.kind == PresetActionKind.COLLAPSE) true else null,
        )
    }
    val used = mutableSetOf<NotificationActionSource>()
    return buildList {
        for (slot in slots.take(NotificationActionStyle.MAX_SLOTS)) {
            if (!slot.visible) continue
            if (!used.add(slot.source)) continue
            val source = when (slot.source) {
                NotificationActionSource.CALLER_FIRST -> callerActions.getOrNull(0)
                NotificationActionSource.CALLER_SECOND -> callerActions.getOrNull(1)
                NotificationActionSource.PRESET_FIRST -> presetSpecs.getOrNull(0)
                NotificationActionSource.PRESET_SECOND -> presetSpecs.getOrNull(1)
            } ?: continue
            add(
                ResolvedNotificationAction(
                    action = source,
                    buttonStyle = slot.buttonStyle,
                    backgroundColor = slot.backgroundColor,
                    textColor = slot.textColor,
                    titleTemplate = slot.titleTemplate,
                    iconPath = slot.iconPath ?: source.iconPath,
                    collapseOnClick = slot.collapseOnClick,
                    place = slot.place,
                ),
            )
            if (size == NotificationActionStyle.MAX_SLOTS) break
        }
    }
}

/**
 * 同类通知聚合：活动数达到 [from] 时在通知栏加一条摘要（个体通知与岛不受影响）。
 *
 * 摘要走该类型引用的预设，占位为 `{count}` / `{kind}` / `{latest}`。
 */
@Serializable
@Keep
data class NotificationAggregationStyle(
    /** 达到多少条开始聚合；0 = 关闭。 */
    val from: Int = 3,
    /** 摘要标题模板；空 = `{count} 条{kind}`。 */
    val summaryTitleTemplate: String = "",
    /** 摘要正文模板；空 = 最新一条的正文。 */
    val summaryTextTemplate: String = "",
) {
    companion object {
        /** 聚合阈值可选档位；0 = 关。 */
        val FROM_OPTIONS = listOf(0, 3, 5)
    }
}

/**
 * 一份完整的呈现样式（模式 / 岛 / 图标 / 模板 / 胶囊 / 超时 / 进度移除 / 通知栏 / 实时 / 动作 / 聚合）。
 *
 * 模板字段为空 = 用调用方给的直给文案；非空则按占位表渲染。**调用方没提供的占位
 * 直接隐藏**（不显示字面量 `{token}`），渲染为空回退直给文案——预设可能被多个类型
 * 引用，模板里混入其它类型的占位时不能把 `{name}` 这种噪声带给用户。
 * 图标为 null = 默认 Luno 单色图标；[icon] 非空时 [iconPath] 是保存时落盘的 PNG
 * （路径失效自动回退默认图标）。
 *
 * **通道行为（重要级 / 声音 / 震动 / 角标）不在本模型里**：通道创建后不可变，归
 * `:capability:notify` 的通道注册表与系统设置页。
 */
@Serializable
@Keep
data class NotificationStyle(
    val mode: NotificationMode = NotificationMode.DEFAULT,
    val island: NotificationIslandStyle = NotificationIslandStyle(),
    val icon: String? = null,
    val iconPath: String? = null,
    val titleTemplate: String = "",
    val textTemplate: String = "",
    val capsuleTemplate: String = "",
    /**
     * 胶囊 / 状态栏短文案上限（字符数）；null = 按类型默认
     * （[NotificationKind.defaultCapsuleMaxChars]：动作提示 20，其他 8）；0 = 不截断。
     */
    val capsuleMaxChars: Int? = null,
    /**
     * 通知超时秒数；0 = 不设超时。
     *
     * 一次性通知到点移除；常驻提醒只在超级岛模式作为岛超时生效（通知栏条目留到用户处理）。
     * Toast 模式读 [toastSeconds]，不读这里。
     */
    val timeoutSeconds: Int = 0,
    /**
     * 进度类通知（点了会更新进度的，如习惯「+1」）点击后自动移除整条通知的延时（秒）。
     *
     * 0 = 不移除（可继续点）。到点前再点一次会重置计时；达标立即移除。读的是**该类型引用
     * 的预设**，不是全局单列设置，所以每份预设可以有自己的收尾节奏。
     */
    val progressDismissSeconds: Int = DEFAULT_PROGRESS_DISMISS_SECONDS,
    /**
     * 强调色（ARGB）；null = 跟随调用方（如习惯色）。
     *
     * 真机只染 `colorTitle` / `highlightColor`（标题与高亮），**不改岛背景**——
     * `bgInfo.colorBg` 在 HyperOS 4 上不生效，故不进模型。只对超级岛生效。
     */
    val accentColor: Int? = null,
    /** 通知栏外观（标准 / 实时 / 岛的条目共用）。 */
    val shade: NotificationShadeStyle = NotificationShadeStyle(),
    /** 实时活动专属。 */
    val live: NotificationLiveStyle = NotificationLiveStyle(),
    /** 动作按钮的预设级默认。 */
    val actions: NotificationActionStyle = NotificationActionStyle(),
    /** 同类聚合。 */
    val aggregation: NotificationAggregationStyle = NotificationAggregationStyle(),
    /** Toast 模式停留秒数（2 / 3 / 5 / 10）。 */
    val toastSeconds: Int = DEFAULT_TOAST_SECONDS,
) {
    /** 胶囊短文案只用于实时 / 超级岛；标准通知与 Toast 不读。 */
    val usesCapsule: Boolean get() = mode == NotificationMode.LIVE || mode == NotificationMode.ISLAND

    /** 超级岛专属设置（岛细节 / 版式 / 进度 / 强调色）只在超级岛模式生效。 */
    val usesIsland: Boolean get() = mode == NotificationMode.ISLAND

    /** Toast 模式：3 秒浮层、不进通知栏常驻、不响应动作。 */
    val usesToast: Boolean get() = mode == NotificationMode.TOAST

    /** 是否配置了任一条文案模板；规则页用它提示「预设会覆盖规则文案」。 */
    val hasContentTemplates: Boolean
        get() = titleTemplate.isNotBlank() || textTemplate.isNotBlank() || capsuleTemplate.isNotBlank()

    companion object {
        /** 非动作提示类型的默认胶囊长度；HyperOS 实测超过约 8 字会被系统裁掉。 */
        const val DEFAULT_CAPSULE_MAX_CHARS = 8

        /** 胶囊截断可选档位（字符）；null = 按类型默认，0 = 不截断。 */
        val CAPSULE_MAX_CHARS_OPTIONS = listOf<Int?>(null, 4, 6, 8, 10, 12, 0)

        /** 通知超时可选档位（秒）：不限 / 5 分钟 / 30 分钟 / 1 小时。 */
        val TIMEOUT_SECONDS_OPTIONS = listOf(0, 300, 1800, 3600)

        /** Toast 默认停留 3 秒。 */
        const val DEFAULT_TOAST_SECONDS = 3

        /** Toast 停留可选档位（秒）。 */
        val TOAST_SECONDS_OPTIONS = listOf(2, 3, 5, 10)

        /** 进度类通知点击后的自动移除延时默认 30 秒：够看清进度、也够补点。 */
        const val DEFAULT_PROGRESS_DISMISS_SECONDS = 30

        /** 自动移除延时可选档位（秒）；0 = 不移除。 */
        val PROGRESS_DISMISS_SECONDS_OPTIONS = listOf(0, 10, 30, 60, 120)
    }
}

/**
 * 一条通知预设：**完整**的一份呈现样式（模式 / 通知超时 / 岛 / 图标 / 模板 / 胶囊长度 /
 * 强调色 / 通知栏 / 实时 / 动作 / 聚合）。
 *
 * 预设是样式的唯一存放处：全局、各通知类型（含 [NotificationKind.PROMPT]）、识别规则都只引用
 * 预设 id，不各自存样式。改样式只能改预设（默认预设与动作提示预设除外——它们可编辑但不可删除；
 * 全局 / 类型引用删预设后回退默认，识别规则引用则回退识别类型的预设）。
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
 * 结构 = 预设库 [presets] + 引用（全局 / 按 [NotificationKind]；识别规则另有
 * `RecognitionNotifySpec.presetId`）。所有通知都经过 `:capability:notify` 的统一门面，
 * 门面只读这里，调用方不各自解析设置。
 *
 * **引用语义**：类型引用为空 = 跟随全局；全局 / 类型引用一个已删除的 id = 回退默认预设
 * （读时兜底，不要求写入方清理）。[NotificationKind.PROMPT] 缺引用时回退「动作提示」预设，
 * 而不是全局预设。调用方的预设覆盖（[styleFor] 的 `presetIdOverride`）缺失时回退该类型的
 * 预设。默认预设恒存在，因此 [styleFor] 永远有结果。
 *
 * **通道行为不在本模型里**：重要级 / 声音 / 震动 / 角标归 `:capability:notify` 的通道注册表，
 * 通道创建后不可变，改行为只能走系统设置或「重建通道」（[channelVersions]）。
 */
@Serializable
@Keep
data class NotificationDisplaySettings(
    val presets: List<NotificationPreset> = DEFAULT_PRESETS,
    /** 全局预设 id（未单独指定类型的通知都走它）。 */
    val globalPresetId: String = DEFAULT_PRESET_ID,
    /** 按类型的预设引用；缺键 = 跟随全局（[NotificationKind.PROMPT] 例外，缺键走提示预设）。 */
    val kindPresetIds: Map<NotificationKind, String> = mapOf(NotificationKind.PROMPT to PROMPT_PRESET_ID),
    /**
     * 通道版本：0 / 缺键 = 用基础通道 id；「重建通道」时自增，生成 `<id>.v2` 这类新通道，
     * 让重要级 / 声音 / 震动重新按类型默认生效（Android 不允许静默改已有通道）。
     */
    val channelVersions: Map<NotificationKind, Int> = emptyMap(),
) {
    /** 按 id 找预设；不存在返回 null。 */
    fun preset(id: String): NotificationPreset? = presets.firstOrNull { it.id == id }

    /** 按 id 取预设；缺失 / 已删除回退默认预设（默认预设总在）。 */
    fun effectivePreset(id: String): NotificationPreset = preset(id)
        ?: preset(DEFAULT_PRESET_ID)
        ?: presets.firstOrNull()
        ?: NotificationPreset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME)

    /** [kind] 的最终生效预设：类型引用 → （动作提示）提示预设 → 全局 → 默认。 */
    fun presetFor(kind: NotificationKind): NotificationPreset {
        val assignedId = kindPresetIds[kind]
        if (assignedId != null) preset(assignedId)?.let { return it }
        if (kind == NotificationKind.PROMPT) {
            preset(PROMPT_PRESET_ID)?.let { return it }
            return PROMPT_PRESET
        }
        return effectivePreset(globalPresetId)
    }

    /** [kind] 的最终生效样式：类型引用 → 全局 → 默认。 */
    fun styleFor(kind: NotificationKind): NotificationStyle = presetFor(kind).style

    /**
     * 带调用方预设覆盖的生效样式。
     *
     * [presetIdOverride] 非空且存在时用它；**不存在（预设已删除）回退 [kind] 的预设**，
     * 不是默认预设——规则的单独覆盖失效后应回到用户给该类型设的基线。
     */
    fun styleFor(
        kind: NotificationKind,
        presetIdOverride: String?,
    ): NotificationStyle = presetIdOverride?.let { preset(it)?.style } ?: styleFor(kind)

    /** 引用了 [presetId] 的通知类型；全局预设只算没有单独引用的类型。 */
    fun kindsReferencing(presetId: String): Set<NotificationKind> = NotificationKind.entries
        .filter { kind -> (kindPresetIds[kind] ?: globalPresetId) == presetId }
        .toSet()

    /** 补上动作提示预设（旧配置没有时读时兜底；写入方不必迁移）。 */
    fun normalized(): NotificationDisplaySettings {
        val hasPromptPreset = preset(PROMPT_PRESET_ID) != null
        val promptAssigned = kindPresetIds[NotificationKind.PROMPT]
        val promptValid = promptAssigned != null && preset(promptAssigned) != null
        if (hasPromptPreset && promptValid) return this
        return copy(
            presets = if (hasPromptPreset) presets else presets + PROMPT_PRESET,
            kindPresetIds = if (promptValid) {
                kindPresetIds
            } else {
                kindPresetIds + (NotificationKind.PROMPT to PROMPT_PRESET_ID)
            },
        )
    }

    /**
     * 是否有任何被引用的预设会用到超级岛 —— 决定启动时要不要做鉴权预热。
     *
     * [extraPresetIds] 给调用方补「不在全局 / 类型引用里」的预设（如识别规则的逐规则
     * 预设引用），否则规则单独选岛预设时启动预热会漏。
     */
    fun usesIsland(extraPresetIds: Collection<String> = emptyList()): Boolean {
        val referenced = buildSet {
            add(globalPresetId)
            addAll(kindPresetIds.values)
            addAll(extraPresetIds)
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

    /**
     * 删除预设：默认预设与动作提示预设不可删；全局 / 类型引用回退默认。
     *
     * 识别规则的逐规则引用不在本对象里，由调用方删除时一并清成 null（跟随识别类型）。
     */
    fun deletePreset(id: String): NotificationDisplaySettings {
        if (id == DEFAULT_PRESET_ID || id == PROMPT_PRESET_ID) return this
        return copy(
            presets = presets.filterNot { it.id == id },
            globalPresetId = if (globalPresetId == id) DEFAULT_PRESET_ID else globalPresetId,
            kindPresetIds = kindPresetIds.mapValues { (_, presetId) ->
                if (presetId == id) DEFAULT_PRESET_ID else presetId
            },
        )
    }

    /** 给某个通知类型指定预设；`null` = 跟随全局（动作提示回退提示预设）。 */
    fun assignPreset(kind: NotificationKind, presetId: String?): NotificationDisplaySettings = copy(
        kindPresetIds = if (presetId == null) {
            kindPresetIds - kind
        } else {
            kindPresetIds + (kind to presetId)
        },
    )

    /** 通道版本（0 = 基础 id）；「重建通道」自增。 */
    fun channelVersion(kind: NotificationKind): Int = channelVersions[kind] ?: 0

    /** 重建通道：版本自增，下一次投递会用新的通道 id 按类型默认重新创建。 */
    fun rebuildChannel(kind: NotificationKind): NotificationDisplaySettings = copy(
        channelVersions = channelVersions + (kind to channelVersion(kind) + 1),
    )

    companion object {
        /** 默认预设 id：恒存在、不可删除，未配置时所有通知都用它。 */
        const val DEFAULT_PRESET_ID = "default"

        /** 默认预设显示名。 */
        const val DEFAULT_PRESET_NAME = "默认"

        /** 动作提示预设 id：缺引用时用它，默认呈现方式是 Toast。 */
        const val PROMPT_PRESET_ID = "prompt"

        /** 动作提示预设显示名。 */
        const val PROMPT_PRESET_NAME = "提示"

        /** 动作提示的兜底预设（旧配置还没补预设时用）。 */
        val PROMPT_PRESET: NotificationPreset = NotificationPreset(
            id = PROMPT_PRESET_ID,
            name = PROMPT_PRESET_NAME,
            style = NotificationStyle(mode = NotificationMode.TOAST),
        )

        /** 出厂预设：默认（标准）+ 动作提示（Toast）。 */
        val DEFAULT_PRESETS: List<NotificationPreset> = listOf(
            NotificationPreset(DEFAULT_PRESET_ID, DEFAULT_PRESET_NAME),
            PROMPT_PRESET,
        )
    }
}
