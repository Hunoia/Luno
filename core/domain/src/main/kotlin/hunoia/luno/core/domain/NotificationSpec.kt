package hunoia.luno.core.domain

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationStyle

/**
 * 一条通知的**内容与行为**（调用方给），呈现机制归 `:capability:notify` 的统一门面。
 *
 * 语义分工（architecture §通知链路）：
 * - 调用方：通知 id、标题正文、占位表、动作语义（`NotificationActionTarget`）、点击 Intent、
 *   常驻语义、强调色、进度；按钮呈现与分发归门面。
 * - 门面：按 [kind] 的预设引用解析样式，按各呈现面自己的文案模板渲染（内置直给内容
 *   token `{title}` / `{body}` / `{capsule}` + 调用方占位），截断胶囊，从通道注册表建通道，
 *   执行 岛 → 实时 → 标准 回退链、选小图标、聚合摘要。
 *
 * 通道 id / 名称 / 默认重要级统一归 `:capability:notify` 的注册表，调用方不再传
 * [NotificationChannelSpec]；[channelOverride] 只留给调试探针。
 */
data class NotificationSpec(
    /** 业务通知类型；Toast 是呈现方式（`NotificationMode.TOAST`），不是类型。 */
    val kind: NotificationKind,
    val notificationId: Int,
    /**
     * 调试探针专用的通道覆盖；业务调用方必须留空（通道由 kind 注册表决定）。
     */
    val channelOverride: NotificationChannelSpec? = null,
    val content: NotificationContent,
    /** true = 常驻（提醒类）；false = 一次性事件，到时 / 点击收走。 */
    val ongoing: Boolean,
    /**
     * 岛上的常驻语义；null = 跟随 [ongoing]。
     *
     * 只影响岛：识别结果这类「通知栏可划掉、但岛要能首发展开」的场景传 true
     * （HyperOS 只有 ongoing 的焦点通知才肯展开大岛）。
     */
    val islandOngoing: Boolean? = null,
    /**
     * 调用方级图标 PNG（识别规则的 per-rule 图标这类）；null = 用该类型的设置图标，
     * 再回退 Luno 默认。
     */
    val iconPath: String? = null,
    /** 强调色（ARGB）：标题 / 高亮文字 / 进度条；不做背景。 */
    val accentColor: Int? = null,
    /** 点击自动收起（一次性通知）；常驻提醒保持 false。 */
    val autoCancel: Boolean = false,
    /**
     * 覆盖该类型引用的预设（识别规则逐规则选预设）；null = 跟随设置。
     *
     * 预设已删除时回退该类型的预设，不跳默认预设。需要配合 [kind] 使用。
     */
    val presetIdOverride: String? = null,
    /** 覆盖「自动展开」；null = 跟随设置。一次性通知由门面强制 false。 */
    val autoExpandOverride: Boolean? = null,
    /** 覆盖「展开停留秒数」；null = 跟随设置。 */
    val expandedSecondsOverride: Int? = null,
    /** 覆盖通知超时（秒）；null = 跟随设置，仍为 0 时用 [oneShotTimeoutFallbackSeconds]。 */
    val timeoutSeconds: Int? = null,
    /** 设置为「不限」时一次性通知的兜底超时（秒）；0 = 不设超时。 */
    val oneShotTimeoutFallbackSeconds: Int = 0,
    /** 点击主体的 Activity Intent URI；null = 不响应点击。 */
    val contentIntentUri: String? = null,
    /** 长按拖拽分享内容；是否启用由设置的 `island.dragShare` 决定。 */
    val share: IslandShareSpec? = null,
    /** 岛 / 通知动作（最多 2 个，超出的丢弃）。 */
    val actions: List<NotificationActionSpec> = emptyList(),
    /** 进度组件（仅标准模式渲染，实时 / 岛会被系统进度卡吃掉），null = 不显示。 */
    val progress: NotificationProgressSpec? = null,
    /** true = 不重新响铃 / 震动（补弹、进度刷新）。 */
    val silent: Boolean = false,
    /** 通知分类（系统过滤 / 排序用）。 */
    val category: NotificationCategory = NotificationCategory.REMINDER,
    /** 锁屏可见性。 */
    val visibility: NotificationVisibility = NotificationVisibility.PRIVATE,
    /** 是否显示时间戳（Toast 语义关掉）。 */
    val showWhen: Boolean = true,
    /**
     * 显式样式：非空 = 跳过设置解析（预设试发 / 调试这类需要指定完整样式的场景）。
     * 普通业务通知（含 Toast）必须留空，否则会绕开用户设置 —— `NotificationSinglePortTest`
     * 拦不住运行时，但 code review 与文档都以此为准。
     */
    val style: NotificationStyle? = null,
)

/** 通道声明（字符串由调用方解析，`:capability:notify` 不碰各 feature 的 R）。 */
data class NotificationChannelSpec(
    val id: String,
    val name: String,
    val description: String = "",
    /** 是否允许桌面角标；提醒类默认关（每条提醒都顶一次角标会刷屏）。 */
    val showBadge: Boolean = false,
)

/**
 * 通知文案：直给值 + 占位表。
 *
 * 各呈现面模板通过内置 token `{title}` / `{body}` / `{capsule}` 引用这里的内容；模板为空或
 * 渲染为空时不显示，不回落直给文案。`capsule` 严格取 `capsuleText`（不回退正文）。
 */
data class NotificationContent(
    val title: String,
    val text: String,
    val capsuleText: String = "",
    val placeholders: Map<String, String> = emptyMap(),
    /** 展开态长文本（`BigTextStyle`）；null = 与 [text] 相同。 */
    val bigText: String? = null,
)

/** 通知栏进度（`Notification.ProgressStyle`，仅 Android 16+ / 标准模式）。 */
data class NotificationProgressSpec(
    val count: Int,
    val target: Int,
    val color: Int? = null,
)

/** 通知分类；映射到 `Notification.CATEGORY_*` 由 `:capability:notify` 做。 */
enum class NotificationCategory { REMINDER, ERROR, STATUS, PROGRESS, SERVICE, MESSAGE }

/** 锁屏可见性；映射到 `Notification.VISIBILITY_*` 由 `:capability:notify` 做。 */
enum class NotificationVisibility { PUBLIC, PRIVATE, SECRET }

/** 统一门面的投递结果（调用方只关心「有没有发出去」时用 [delivered]）。 */
enum class NotificationPostResult {
    /** 岛投递并通过校验。 */
    ISLAND,

    /** 实时（promoted）通道。 */
    LIVE,

    /** 标准通知。 */
    STANDARD,

    /** Toast 呈现（3 秒后自动消失、不进通知栏常驻）。 */
    TOAST,

    /** 通知被关闭 / 无权限 / 构造失败：什么都没发。 */
    SKIPPED,
    ;

    val delivered: Boolean get() = this != SKIPPED
}
