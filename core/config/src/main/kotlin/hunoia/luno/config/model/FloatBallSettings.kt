package hunoia.luno.config.model

import androidx.annotation.Keep
import hunoia.luno.config.model.alert.ActionAlertSettings
import hunoia.luno.config.model.alert.MomentAlertSettings
import hunoia.luno.config.model.alert.TouchButtonAlertSettings
import hunoia.luno.core.domain.StoredAction
import kotlinx.serialization.Serializable

/**
 * 悬浮球配置。
 *
 * 挂在 [ActionSettings.floatBall] 下才能顺着 ConfigProvider → SettingsStore →
 * SettingsState 到达 `:service` 进程的 `FloatBallService`；挂到别的域会静默失效。
 * 位置坐标归一化（0..1），横竖屏各存一份，转屏后各用各的落点。
 * 按住即拖（无长按门槛），松手落位；点按 = 抬手未超 touchSlop 时执行 [tapAction]；
 * 长按 = 按住不动到 [longPressMs] 执行 [longPressAction]，触发后本次手势不再跟手。
 */
@Serializable
@Keep
data class FloatBallPosition(
    /** 归一化横坐标（球窗顶边 / 屏宽）。 */
    val x: Float = FloatBallDefaults.X,
    /** 归一化纵坐标（球窗顶边 / 屏高）。 */
    val y: Float = FloatBallDefaults.Y,
    /** 左手侧球高度锚点（归一化 y，手动停靠时记忆）。null = 未记忆。 */
    val leftAnchorY: Float? = null,
    /** 右手侧球高度锚点。 */
    val rightAnchorY: Float? = null,
)

/** 落到新位置：只有 [left] 对应那一侧的高度锚点跟着更新，另一侧与未拖到侧的旧锚点保留。 */
fun FloatBallPosition.withAnchorY(left: Boolean, x: Float, y: Float): FloatBallPosition = copy(
    x = x,
    y = y,
    leftAnchorY = if (left) y else leftAnchorY,
    rightAnchorY = if (!left) y else rightAnchorY,
)

@Serializable
@Keep
data class CapsuleBallPosition(
    /** 竖屏落点；null = 尚未写过，按默认值/旧剪贴板球坐标推导。 */
    val portrait: FloatBallPosition? = null,
    /** 横屏落点；null = 尚未写过。 */
    val landscape: FloatBallPosition? = null,
) {
    fun position(landscape: Boolean): FloatBallPosition? = if (landscape) this.landscape else portrait

    /** 只改当前朝向那份落点；未写过时用 [base] 起手。 */
    fun withPosition(
        landscape: Boolean,
        base: FloatBallPosition,
        transform: (FloatBallPosition) -> FloatBallPosition,
    ): CapsuleBallPosition = if (landscape) {
        copy(landscape = transform(this.landscape ?: base))
    } else {
        copy(portrait = transform(this.portrait ?: base))
    }
}

/**
 * 一颗内容球的自定义图标（通知球 / 建议球各一份，互不跟随）。
 *
 * [path] 为 null 表示用该球自己的默认面：通知球显示通知应用图标（无通知时铃铛），
 * 建议球显示灯泡。内容球**不读**主球的 [FloatBallSettings.customIconPath]，
 * 主球换图不会连带改掉胶囊球。
 */
@Serializable
@Keep
data class BallCustomIcon(
    /** filesDir/floatball_icon/ 下的绝对路径；null = 未自定义。 */
    val path: String? = null,
    /** 图标在球面内的缩放（1.0 = 填满球径）。 */
    val scale: Float = 1f,
    /** 归一化横向偏移（-0.5..0.5）。 */
    val offsetX: Float = 0f,
    /** 归一化纵向偏移（-0.5..0.5）。 */
    val offsetY: Float = 0f,
    /** 整体透明度（0.1..1.0）。 */
    val alpha: Float = 1f,
)

@Serializable
@Keep
data class FloatBallSettings(
    val enabled: Boolean = FloatBallDefaults.Enabled,
    val sizeDp: Float = FloatBallDefaults.SizeDp,
    val color: Int = FloatBallDefaults.Color,
    val colorSource: ColorSource = ColorSource.Theme,
    val colorThemeKey: ThemeColorKey = ThemeColorKey.Primary,
    /** 单击球执行的动作。为 null 表示单击无响应。 */
    val tapAction: StoredAction? = null,
    /**
     * 长按球执行的动作：按住不动到 [longPressMs] 触发（先动 = 拖；触发后本次手势
     * 不再跟手，与触钮子手势同仲裁）。null = 长按无行为。
     */
    val longPressAction: StoredAction? = null,
    /** 长按触发时长（ms），滑杆范围 [FloatBallDefaults.LongPressMsMin]..[FloatBallDefaults.LongPressMsMax]。 */
    val longPressMs: Long = FloatBallDefaults.LongPressMs,
    /**
     * 拖入判定区松手执行的动作（彩蛋）：球心落进 [dropZone] 判定区时球面高亮，
     * 松手执行动作后球仍按普通落位吸附边缘。null = 无彩蛋，判定区不参与。
     */
    val dropAction: StoredAction? = null,
    /** 竖屏判定区（归一化矩形）；null = 未自定义，用默认居中 [FloatBallDefaults.defaultDropZone]。 */
    val dropZonePortrait: WindowBounds? = null,
    /** 横屏判定区；语义同 [dropZonePortrait]。 */
    val dropZoneLandscape: WindowBounds? = null,
    /** 拖入判定区（彩蛋）瞬间触发一次振动提示（进区边沿震一次，离开不震）。 */
    val dropZoneVibrate: Boolean = true,
    /**
     * 静置多久后变暗缩小。0 = 关闭。
     */
    val idleDimDelayMs: Long = FloatBallDefaults.IdleDimDelayMs,
    /** 跟随持机手：手势碰了哪侧，球就即时移到哪侧（试验）。 */
    val followHand: Boolean = FloatBallDefaults.FollowHand,
    /** 竖屏落点。 */
    val portrait: FloatBallPosition = FloatBallPosition(),
    /** 横屏落点。 */
    val landscape: FloatBallPosition = FloatBallPosition(),
    /** 通知球位置（独立球，点按展开自己的胶囊）。 */
    val notificationBallPosition: CapsuleBallPosition = CapsuleBallPosition(),
    /** 结果球位置（分发规则的结果胶囊挂在这颗球上）。 */
    val resultBallPosition: CapsuleBallPosition = CapsuleBallPosition(),
    /** 通知胶囊（独立开关，宿主同为 FloatBallService）：未命中的普通通知到达时从通知球向左展开。 */
    val notificationCapsule: NotificationCapsuleSettings = NotificationCapsuleSettings(),
    /** 结果胶囊：分发规则的胶囊档结果从这里展开。**没有开关**——有结果就会显示。 */
    val resultCapsule: ResultCapsuleSettings = ResultCapsuleSettings(),
    /** 当前界面悬浮窗（部件「钉悬浮」拉起，内容实时读 ForegroundActivityHub）：位置 / 尺寸 / 停靠侧。 */
    val activityFloat: ActivityFloatSettings = ActivityFloatSettings(),
    /** 两条队列的 TTL 与容量。 */
    val inbox: BallInboxSettings = BallInboxSettings(),
    /**
     * 自定义球面图标文件路径（filesDir/floatball_icon/ 下的绝对路径，选中时从内容 URI 复制，
     * 不依赖临时授权）。null = 默认彩色圆底 + 动作图标。
     * GIF 动画 / PNG / WebP 静态均支持（Coil GifDecoder，见 App.newImageLoader）。
     */
    val customIconPath: String? = null,
    /**
     * 自定义图标在球面内的缩放（裁剪预览确认值；1.0 = 填满球径）。
     * 与 [customIconOffsetX]/[customIconOffsetY] 一起构成 `graphicsLayer` 变换。
     */
    val customIconScale: Float = 1f,
    /** 自定义图标横向偏移（归一化，-0.5..0.5）。 */
    val customIconOffsetX: Float = 0f,
    /** 自定义图标纵向偏移（归一化，-0.5..0.5）。 */
    val customIconOffsetY: Float = 0f,
    /** 自定义图标整体透明度（0.1..1.0；0.1 下限防止完全透明找不着球）。 */
    val customIconAlpha: Float = 1f,
    /** 静置时暂停动图动画（与球静置变暗缩小同判定点），省电。 */
    val customIconPauseWhenIdle: Boolean = false,
    /** 动作触发动效：每种动作 / 每个动作库条目绑一份预设，执行成功后播（默认关）。 */
    val actionAlert: ActionAlertSettings = ActionAlertSettings(),
    /** 锁屏动画：独立的 Cover 预设库，压黑后锁屏（默认关；无预设时不可播）。 */
    val lockAlert: MomentAlertSettings = MomentAlertSettings(),
    /** 触钮动效：按下即播，每个触钮单独绑预设（默认关）。 */
    val buttonAlert: TouchButtonAlertSettings = TouchButtonAlertSettings(),
) {
    fun position(landscape: Boolean): FloatBallPosition = if (landscape) this.landscape else portrait

    /** 当前朝向的判定区；未自定义时用默认居中矩形（竖横同一组占比）。 */
    fun dropZone(landscape: Boolean): WindowBounds = (if (landscape) dropZoneLandscape else dropZonePortrait)
        ?: FloatBallDefaults.defaultDropZone()

    val colorSpec: ColorSpec
        get() = ColorSpec(colorSource, colorThemeKey, color)

    /** 通知球落点：没写过用右缘 y=0.30。 */
    fun notificationBall(landscape: Boolean): FloatBallPosition = notificationBallPosition.position(landscape)
        ?: FloatBallPosition(x = FloatBallDefaults.X, y = FloatBallDefaults.NotificationBallY)

    /**
     * 结果球落点：新字段没写过时用右缘 y=0.54。
     */
    fun resultBall(landscape: Boolean): FloatBallPosition = resultBallPosition.position(landscape)
        ?: FloatBallPosition(
            x = FloatBallDefaults.X,
            y = FloatBallDefaults.ResultBallY,
        )
}

/** 只改当前朝向那份落点。 */
fun FloatBallSettings.withPosition(
    landscape: Boolean,
    transform: (FloatBallPosition) -> FloatBallPosition,
): FloatBallSettings = if (landscape) {
    copy(landscape = transform(this.landscape))
} else {
    copy(portrait = transform(portrait))
}

/** 只写当前朝向那份判定区（判定区调整页确认时用）。 */
fun FloatBallSettings.withDropZone(landscape: Boolean, zone: WindowBounds): FloatBallSettings = if (landscape) copy(dropZoneLandscape = zone) else copy(dropZonePortrait = zone)

/**
 * 胶囊手势槽绑定的内置行为（仅互选，不接动作库）。
 * 存储字段保存原值；读时经各胶囊设置类的 `*Behavior` 归一化属性收口——
 * 槽位不允许的行为（手改数据 / 旧备份）回退到该槽的出厂默认，规则见各属性 KDoc。
 */
@Serializable
@Keep
enum class CapsuleGestureBehavior {
    /** 无行为。 */
    NONE,

    /** 忽略该行（移除 + 同源重弹抑制）。 */
    IGNORE_ROW,

    /** 收起整个胶囊。 */
    COLLAPSE,

    /** 打开该行的操作菜单（仅结果行长按合法）。 */
    MENU,

    /** 清空该胶囊队列（仅球长按合法；清空后球随可见性刷新自然消失）。 */
    CLEAR_QUEUE,

    /** 打开收起球的「管理」菜单（仅球长按合法；项按来源过滤）。 */
    MANAGE,
}

/**
 * 两条队列配置：通知与结果各自计时，容量可分别覆盖共享默认值。
 * 钉住项不参与 TTL；容量包含钉住项。
 */
@Serializable
@Keep
data class BallInboxSettings(
    /** 通知在通知胶囊中的保留时长（ms）。 */
    val notificationTtlMs: Long = FloatBallDefaults.InboxNotificationTtlMs,
    /**
     * 结果在结果胶囊中的保留时长（ms）；验证码固定 5 分钟，不受此项影响。
     * 旧名 clipboardTtlMs（剪贴板球时代误称）：改名即迁移，旧落盘键被 ignoreUnknownKeys
     * 丢弃、全部设备落新默认（§11.2）。结果按「即时提示」口径默认只留 60s。
     */
    val resultTtlMs: Long = FloatBallDefaults.InboxResultTtlMs,
    /** 共享容量默认值。 */
    val capacity: Int = FloatBallDefaults.InboxCapacity,
    /** 通知队列容量覆盖；null = 用 [capacity]。 */
    val notificationCapacity: Int? = null,
    /** 建议队列容量覆盖；null = 用 [capacity]。 */
    val resultCapacity: Int? = null,
)

object FloatBallDefaults {
    const val Enabled = false
    const val X = 0.92f
    const val Y = 0.42f
    const val SizeDp = 48f

    /** 视觉尺寸下限 = 命中区硬下限（ui-guidelines §4.6：窗口/命中区 ≥ 48dp）。 */
    const val MinSizeDp = 48f
    const val MaxSizeDp = 96f

    /** 自定义色快照占位；默认 [FloatBallSettings.colorSource] = Theme 跟随主题主色。 */
    val Color: Int = 0

    /** 静置延时（ms），0 = 关；滑杆上下限与默认值同源。 */
    const val IdleDimDelayMs = 3_000L
    const val IdleDimDelayMsMin = 0L
    const val IdleDimDelayMsMax = 8_000L

    /** 内容球（通知 / 建议）静置变暗默认值：0 = 关，不改变原先的常亮行为。 */
    const val CapsuleIdleDimDelayMs = 0L

    const val IdleDimAlpha = 0.5f

    /**
     * 静置出屏比例：球径的一半移到屏幕外（语义是横向偏移而非等比缩小）。
     * 与 ui-guidelines §4.6 一致（半个球身出屏，只剩半圆）。
     */
    const val IdleOutRatio = 0.5f

    const val PressScale = 0.9f

    /** touchSlop（dp），点按与拖动分界。 */
    const val TouchSlopDp = 12f

    /** 长按动作触发时长（ms）默认值与滑杆上下限（与动作面板的长按口径同范围）。 */
    const val LongPressMs = 500L
    const val LongPressMsMin = 200L
    const val LongPressMsMax = 1200L

    /** 判定区默认占比：居中、宽 / 高约屏宽（高）的 1/3 × 1/4，竖横同一组。 */
    const val DropZoneWidthFraction = 1f / 3f
    const val DropZoneHeightFraction = 1f / 4f

    /** 未自定义时的判定区：以屏幕中心为中心的 [DropZoneWidthFraction] × [DropZoneHeightFraction]。 */
    fun defaultDropZone(): WindowBounds = WindowBounds(
        x = (1f - DropZoneWidthFraction) / 2f,
        y = (1f - DropZoneHeightFraction) / 2f,
        width = DropZoneWidthFraction,
        height = DropZoneHeightFraction,
    )

    /** 键盘弹出时球与键盘顶边的间距（dp）。 */

    /** 键盘让位额外抬升：键盘顶上一般还有应用自己的输入栏/发送按钮，只留 ImeMargin 会挡住它。 */
    const val ImeExtraLiftDp = 48f

    const val ImeMarginDp = 8f

    /** 跟随持机手（试验）。 */
    const val FollowHand = false

    /** 通知胶囊：自动收起时长默认值与滑杆上下限（ms）。 */
    const val CapsuleAutoHideMs = 5_000L
    const val CapsuleAutoHideMsMin = 3_000L
    const val CapsuleAutoHideMsMax = 10_000L

    /** 胶囊交互（阶段 1 / 3）：拖动关闭、点外部收起、按应用分组默认都开。 */
    const val CapsuleDragToDismiss = true
    const val CapsuleCloseOnOutsideTap = true
    const val CapsuleGroupByApp = true

    /**
     * 胶囊底色不透明度默认值与滑杆上下限（百分数）。
     *
     * 只调**底色**的 alpha，文字 / 图标不跟着变淡；收起圆 / 行底色 / 形变面三处共用同一系数
     * （渲染端走 `CapsuleSurface.surfaceAlpha`）。
     */
    const val CapsuleOpacityPercent = 88
    const val CapsuleOpacityPercentMin = 0
    const val CapsuleOpacityPercentMax = 100

    /** 通知胶囊：滑掉后的重弹抑制开关、时间窗默认值与滑杆上下限（ms）。 */
    const val CapsuleDismissSuppressEnabled = true
    const val CapsuleDismissSuppressMs = 10_000L
    const val CapsuleDismissSuppressMsMin = 3_000L
    const val CapsuleDismissSuppressMsMax = 60_000L

    /** 通知胶囊：「只显示胶囊」开关默认值（关：系统通知照常显示在通知栏）。 */
    const val CapsuleHideSystemNotification = false

    /** 内容胶囊（通知 / 结果）同屏可见行数默认值与滑杆上下限（行）。 */
    const val CapsuleVisibleRows = 3
    const val CapsuleVisibleRowsMin = 1
    const val CapsuleVisibleRowsMax = 5

    /** 内容胶囊（通知 / 结果）收起态行高默认值与滑杆上下限（dp）。下限与 §4.6 命中区硬下限同源。 */
    const val CapsuleRowHeightDp = 56
    const val CapsuleRowHeightDpMin = 48
    const val CapsuleRowHeightDpMax = 72

    /**
     * 内容胶囊（通知 / 结果）最大宽度默认值与滑杆上下限（dp）。
     *
     * 语义是**上限**不是固定宽：内容短就贴内容，超过上限走省略 / 滚动；上限本身仍受
     * 「屏宽 − 中侧余量 − 屏缘留白」硬夹（`CapsuleWidths`）。两源各一份设置、默认同值。
     */
    const val CapsuleMaxWidthDp = 250
    const val CapsuleMaxWidthDpMin = 140
    const val CapsuleMaxWidthDpMax = 400

    /** 剪贴板球：自动收起时长默认值与滑杆上下限（ms）。 */
    const val ClipboardBallAutoHideMs = 5_000L
    const val ClipboardBallAutoHideMsMin = 3_000L
    const val ClipboardBallAutoHideMsMax = 10_000L

    /** 统一收件箱：来源 TTL 默认值与滑杆上下限（ms）。 */
    const val InboxNotificationTtlMs = 120_000L
    const val InboxNotificationTtlMsMin = 30_000L
    const val InboxNotificationTtlMsMax = 600_000L

    /** 结果 TTL 默认 60s（即时提示口径）与滑杆上下限；验证码走 per-item 5 分钟覆盖。 */
    const val InboxResultTtlMs = 60_000L
    const val InboxResultTtlMsMin = 30_000L
    const val InboxResultTtlMsMax = 600_000L

    /** 三球默认落点：右缘纵向错开。 */
    const val NotificationBallY = 0.30f
    const val ResultBallY = 0.54f

    /** 统一收件箱容量默认值与滑杆上下限。 */
    const val InboxCapacity = 10
    const val InboxCapacityMin = 1
    const val InboxCapacityMax = 10

    /** 自定义图标透明度滑杆上下限（下限 0.1：全透明会让球找不着）。 */
    const val CustomIconAlphaMin = 0.1f
    const val CustomIconAlphaMax = 1f
}
