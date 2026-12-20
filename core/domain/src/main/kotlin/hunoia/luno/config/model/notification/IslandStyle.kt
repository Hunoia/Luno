package hunoia.luno.config.model.notification

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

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
    /** 无焦点权限时退化为普通通知而非丢弃（`filterWhenNoPermission`）。 */
    val filterWhenNoPermission: Boolean = false,
    /** 岛排序优先级（`param_island.islandPriority`）。 */
    val islandPriority: Int = DEFAULT_ISLAND_PRIORITY,
    /** 点击后的 reopen 行为（`param_v2.reopen`）。 */
    val reopen: IslandReopenMode = IslandReopenMode.CLOSE,
    /** 状态栏 ticker 是否带图标（`tickerPic`）。 */
    val tickerIcon: Boolean = true,
    /** 息屏文案是否带图标（`aodPic`）。 */
    val aodIcon: Boolean = true,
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

        /** `islandPriority` 默认值。 */
        const val DEFAULT_ISLAND_PRIORITY = 2

        /** `islandPriority` 可选档位：0-1 较低，2 高（默认）。 */
        val ISLAND_PRIORITY_OPTIONS = listOf(0, 1, 2)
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
    /** 底部提示标签底色（`hintInfo.colorContentBg`）；null = 系统默认。 */
    val hintBgColor: Int? = null,
    /** 展开卡副标题模板（`baseInfo.subTitle`）；空 = 不写。 */
    val subTitleTemplate: String = "",
    /** 展开卡补充标题模板（`baseInfo.extraTitle`）；空 = 不写。 */
    val extraTitleTemplate: String = "",
    /** 展开卡特殊标题模板（`baseInfo.specialTitle`）；空 = 不写。 */
    val specialTitleTemplate: String = "",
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

/** `param_v2.reopen` 的取值。 */
@Serializable
@Keep
enum class IslandReopenMode(
    val jsonValue: String,
) {
    /** 点击后关闭。 */
    CLOSE("close"),

    /** 点击后打开。 */
    OPEN("open"),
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
    /** 进度条渲染位置：顶部 `progressInfo` 或大岛 B 区 `progressTextInfo`。 */
    val placement: IslandProgressPlacement = IslandProgressPlacement.TOP_LEVEL,
    /** `progressTextInfo.progressInfo.colorReach`；null = 跟随强调色。 */
    val reachColor: Int? = null,
    /** `progressTextInfo.progressInfo.colorUnReach`；null = 系统默认。 */
    val unreachColor: Int? = null,
    /** 进度文本前置小标题（`progressTextInfo.textInfo.frontTitle`）。 */
    val frontTitle: String = "",
    /** 进度文本主标题（`progressTextInfo.textInfo.title`）；空 = `{percent}%`。 */
    val textTitle: String = "",
    /** 进度文本副内容（`progressTextInfo.textInfo.content`）。 */
    val content: String = "",
    /** 进度文本窄体字（`progressTextInfo.textInfo.narrowFont`）。 */
    val narrowFont: Boolean = false,
    /** 进度文本高亮主标题（`progressTextInfo.textInfo.showHighlightColor`）。 */
    val highlightColor: Boolean = true,
) {
    companion object {
        /** 固定进度可选档位（百分数）。 */
        val FIXED_PERCENT_OPTIONS = listOf(10, 25, 50, 75, 100)
    }
}

/** 岛内进度条渲染位置。 */
@Serializable
@Keep
enum class IslandProgressPlacement {
    /** 顶层 `param_v2.progressInfo`（现状）。 */
    TOP_LEVEL,

    /** 大岛 B 区 `bigIslandArea.progressTextInfo`。 */
    BIG_AREA,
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
) {
    companion object {
        /** 图标动效帧数可选档位；0 = 不写。 */
        val FRAMES_OPTIONS = listOf(0, 2, 4, 6, 8)
    }
}
