package hunoia.luno.config.model

import androidx.annotation.Keep
import hunoia.luno.config.model.alert.AlertLibrary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 读时归一化：[this] 不在 [allowed] 里（手改数据 / 旧备份）就回 [fallback]。 */
private fun CapsuleGestureBehavior.coerceTo(
    allowed: Set<CapsuleGestureBehavior>,
    fallback: CapsuleGestureBehavior,
): CapsuleGestureBehavior = if (this in allowed) this else fallback

private val BallLongPressAllowed =
    setOf(
        CapsuleGestureBehavior.NONE,
        CapsuleGestureBehavior.CLEAR_QUEUE,
        CapsuleGestureBehavior.MANAGE,
    )
private val ResultRowLongPressAllowed =
    setOf(CapsuleGestureBehavior.NONE, CapsuleGestureBehavior.IGNORE_ROW, CapsuleGestureBehavior.MENU)
private val NotificationRowLongPressAllowed =
    setOf(CapsuleGestureBehavior.NONE, CapsuleGestureBehavior.IGNORE_ROW, CapsuleGestureBehavior.MENU)
private val RowSwipeAllowed =
    setOf(CapsuleGestureBehavior.NONE, CapsuleGestureBehavior.IGNORE_ROW, CapsuleGestureBehavior.COLLAPSE)

/**
 * 通知胶囊配置：普通通知到达时从通知球向左展开「图标 + 标题 + 正文」，
 * 点击直达（通知 contentIntent 优先，失败回退启动应用），[autoHideMs] 后自动收起。
 */
@Serializable
@Keep
data class NotificationCapsuleSettings(
    val enabled: Boolean = false,
    /** 通知球独立跟手：手势碰哪侧，通知球就挪到哪侧。 */
    val followHand: Boolean = false,
    /** 通知球自定义图标；未设置时用通知应用图标 / 铃铛，不跟随主球。 */
    val customIcon: BallCustomIcon = BallCustomIcon(),
    /** 通知球颜色；[ColorSpec.isUnset] 时跟随主题主色（不随悬浮球）。 */
    val ballColor: ColorSpec = ColorSpec.Unset,
    /** 胶囊背景色；[ColorSpec.isUnset] 时跟随主题主色（不随悬浮球）。 */
    val backgroundColor: ColorSpec = ColorSpec.Unset,
    /** 胶囊底色不透明度（百分数，0–100）：只调**底色** alpha；语义见 [FloatBallDefaults.CapsuleOpacityPercent]。 */
    val opacityPercent: Int = FloatBallDefaults.CapsuleOpacityPercent,
    /** 胶囊最大宽度（dp，140–400）：内容仍贴内容，超上限走省略 / 滚动；读请走 [capsuleMaxWidthDp]。 */
    val maxWidthDp: Int = FloatBallDefaults.CapsuleMaxWidthDp,
    /** 通知球静置多久后变暗并半出屏；0 = 关闭（默认，保持内容球常亮）。 */
    val idleDimDelayMs: Long = FloatBallDefaults.CapsuleIdleDimDelayMs,
    /** 弹出后多少 ms 自动收起（3–10s，设置页滑杆约束）。 */
    val autoHideMs: Long = FloatBallDefaults.CapsuleAutoHideMs,
    /** 应用黑名单：这些包的通知不弹胶囊。 */
    val blocklist: List<String> = emptyList(),
    /** 开启后：进入通知胶囊的系统通知从通知栏隐藏/清掉，只显示胶囊。 */
    val hideSystemNotification: Boolean = FloatBallDefaults.CapsuleHideSystemNotification,
    /**
     * 同屏可见行数（1–5）：胶囊内最多同时显示几条通知，超出部分竖向滚动查看。
     * 只影响展示，不改变队列容量（[BallInboxSettings.notificationCapacity]）。
     */
    val visibleRows: Int = FloatBallDefaults.CapsuleVisibleRows,
    /** 收起态行高设置（dp）：胶囊自己的大小，48–72；读请走 [capsuleRowHeightDp]。 */
    val rowHeightDp: Int = FloatBallDefaults.CapsuleRowHeightDp,
    /** 用户滑掉后，同一应用的通知在 [dismissSuppressMs] 内再次更新也不再弹。 */
    val dismissSuppressEnabled: Boolean = FloatBallDefaults.CapsuleDismissSuppressEnabled,
    /** 抑制重弹的时间窗（ms，设置页滑杆约束）。 */
    val dismissSuppressMs: Long = FloatBallDefaults.CapsuleDismissSuppressMs,
    /** 到达提示动效：新通知把胶囊从隐藏拉起时播放一次，播完即停（默认关，默认未选预设）。 */
    @SerialName("alert_v7")
    val alert: NotificationAlertSettings = NotificationAlertSettings(),
    /**
     * 动效素材库（调色板 + 用户预设）：与 [alert] 平级，样式换代 / `alert_v7` 重置都不动这里。
     */
    val alertLibrary: AlertLibrary = AlertLibrary(),
    /** 存储原值，读请走 [ballLongPressBehavior]。 */
    val ballLongPress: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    /** 存储原值，读请走 [rowLongPressBehavior]。 */
    val rowLongPress: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    /** 存储原值，读请走 [rowSwipeAwayBehavior]。 */
    val rowSwipeAway: CapsuleGestureBehavior = CapsuleGestureBehavior.IGNORE_ROW,
    /** 存储原值，读请走 [rowSwipeTowardBehavior]。 */
    val rowSwipeToward: CapsuleGestureBehavior = CapsuleGestureBehavior.COLLAPSE,
    /** 收起球拖到底部删除目标松手时清空队列（默认开）。 */
    val dragToDismiss: Boolean = FloatBallDefaults.CapsuleDragToDismiss,
    /** 展开态点胶囊外空白处收起（默认开）。 */
    val closeOnOutsideTap: Boolean = FloatBallDefaults.CapsuleCloseOnOutsideTap,
    /** 通知按应用分组：同包多条折叠成一簇（默认开；结果胶囊不分组）。 */
    val groupByApp: Boolean = FloatBallDefaults.CapsuleGroupByApp,
) {

    /** 生效行高（dp）：夹在 48–72。 */
    val capsuleRowHeightDp: Int
        get() = rowHeightDp.coerceIn(
            FloatBallDefaults.CapsuleRowHeightDpMin,
            FloatBallDefaults.CapsuleRowHeightDpMax,
        )

    /** 生效最大宽度（dp）：夹在 140–400。 */
    val capsuleMaxWidthDp: Int
        get() = maxWidthDp.coerceIn(
            FloatBallDefaults.CapsuleMaxWidthDpMin,
            FloatBallDefaults.CapsuleMaxWidthDpMax,
        )

    /** 通知球长按行为：仅允许 无 / 清空队列 / 管理，其余归 无。 */
    val ballLongPressBehavior: CapsuleGestureBehavior
        get() = ballLongPress.coerceTo(BallLongPressAllowed, CapsuleGestureBehavior.NONE)

    /** 通知行长按行为：仅允许 无 / 忽略该行，其余归 无。 */
    val rowLongPressBehavior: CapsuleGestureBehavior
        get() = rowLongPress.coerceTo(NotificationRowLongPressAllowed, CapsuleGestureBehavior.NONE)

    /** 通知行背球侧滑行为：仅允许 忽略该行 / 收起胶囊 / 无，其余归 忽略该行（现行为）。 */
    val rowSwipeAwayBehavior: CapsuleGestureBehavior
        get() = rowSwipeAway.coerceTo(RowSwipeAllowed, CapsuleGestureBehavior.IGNORE_ROW)

    /** 通知行向球侧滑行为：集合同上，其余归 收起胶囊（现行为）。 */
    val rowSwipeTowardBehavior: CapsuleGestureBehavior
        get() = rowSwipeToward.coerceTo(RowSwipeAllowed, CapsuleGestureBehavior.COLLAPSE)
}

/**
 * 新通知到达提示动效配置（v4）：总开关 + 单选预设 + 全局强度 / 速度。
 *
 * 事件驱动、一次性播放：默认只在「通知到达把胶囊从隐藏拉起」的时机播放，播完自动停；
 * 熄屏 / 锁屏 / 勿扰不播。[playOnEveryNotification] 打开后胶囊已可见的新通知也播
 * （在播时跳过：不排队、不打断）。
 *
 * **打开开关但没选预设 = 不播**：设置页显示空状态并引导去选，不伪装成已生效。
 * 预设内部可以组合多层（见 [AlertPreset.layers]），层级上限与同类上限由
 * [AlertLimits] 统一约束，宿主由层自己的 [AlertFamily] 决定。
 *
 * **挂载键是 `alert_v7`**：模型自 v4 起经 v6（换 `AlertFamily`、删旧枚举值）、v7（参数拆族级 / 形态级）
 * 两次破坏性变更，按键代际换键：旧 `alert_v2` / `alert_v3` / `alert_v4` 子树整块被严格 JSON 的
 * `ignoreUnknownKeys` 跳过，动效回落默认（动作面板 / 悬浮球 / 识别器不受影响）。
 * 调色板与用户预设放在平级的 [NotificationCapsuleSettings.alertLibrary]。
 */
@Serializable
@Keep
data class NotificationAlertSettings(
    /** 到达提示总开关；默认关。 */
    val enabled: Boolean = false,
    /**
     * 当前选中的预设（素材库）；null = 未选，不播；
     * [AlertRandomPresetId] = 每次播放从素材库随机挑一个。
     */
    val presetId: String? = null,
    /** 全局强度（50–200，UI 下限）：只乘 alpha，不改尺寸 / 粒子数。 */
    val intensityPercent: Int = 100,
    /** 全局速度（25–400）：只缩放单循环与总时长，不改层数 / 粒子数。 */
    val speedPercent: Int = 100,
    /** 胶囊已可见时的新通知也播；有动画在播就不播（不排队、不打断）。 */
    val playOnEveryNotification: Boolean = false,
    /** 动效独立黑名单（不复用通知胶囊黑名单）：这些包的通知到达不播动效，但胶囊照常显示。 */
    val appBlocklist: List<String> = emptyList(),
    /** 动效回退颜色；[ColorSpec.isUnset] 时跟随主题主色。 */
    val color: ColorSpec = ColorSpec.Unset,
    /** 揭示类可读取通知标题 / 正文（默认开）；关闭时只做无文字的颜色 / 几何效果。 */
    val readNotificationText: Boolean = true,
) {
    /** 生效强度倍率（1 = 预设原样）。 */
    val intensityScale: Float
        get() = intensityPercent.toFloat() / 100f

    /** 生效全局速度倍率（1 = 基准）。 */
    val speedScale: Float
        get() = speedPercent.toFloat() / 100f
}

/**
 * 结果胶囊配置：分发规则的胶囊档结果从这里展开，[autoHideMs] 后自动收起。
 *
 * **没有 `enabled`**：胶囊是规则结果的呈现面，不是一项可以单独关掉的功能。
 * 要不要出结果由规则表（含各来源的读取开关）决定；要停就删规则或关它的开关。
 * 后台读剪贴板依赖 Shizuku 以 shell 身份读取（新 ROM 不向后台应用投递剪贴板回调，
 * 无障碍也不豁免），读不到内容就什么都不发生。
 */
@Serializable
@Keep
data class ResultCapsuleSettings(
    /** 结果球独立跟手：手势碰哪侧，结果球就挪到哪侧。 */
    val followHand: Boolean = false,
    /** 结果球自定义图标；未设置时用灯泡，不跟随主球。 */
    val customIcon: BallCustomIcon = BallCustomIcon(),
    /** 结果球颜色；[ColorSpec.isUnset] 时跟随主题主色（不随悬浮球）。 */
    val ballColor: ColorSpec = ColorSpec.Unset,
    /** 胶囊背景色；[ColorSpec.isUnset] 时跟随主题主色（不随悬浮球）。 */
    val backgroundColor: ColorSpec = ColorSpec.Unset,
    /** 胶囊底色不透明度（百分数，0–100）：只调**底色** alpha；语义见 [FloatBallDefaults.CapsuleOpacityPercent]。 */
    val opacityPercent: Int = FloatBallDefaults.CapsuleOpacityPercent,
    /** 胶囊最大宽度（dp，140–400）：内容仍贴内容，超上限走省略 / 滚动；读请走 [capsuleMaxWidthDp]。 */
    val maxWidthDp: Int = FloatBallDefaults.CapsuleMaxWidthDp,
    /** 结果球静置多久后变暗并半出屏；0 = 关闭（默认，保持内容球常亮）。 */
    val idleDimDelayMs: Long = FloatBallDefaults.CapsuleIdleDimDelayMs,
    // 情景识别的开关与名单已搬到 [RecognitionSettings]（它是识别器的第五个输入源，
    // 挂在结果胶囊下会让「按来源配置」散在两处）。
    /** 弹出后多少 ms 自动收起（3–10s，设置页滑杆约束）。 */
    val autoHideMs: Long = FloatBallDefaults.ClipboardBallAutoHideMs,
    /**
     * 同屏可见行数（1–5）：胶囊内最多同时显示几条结果，超出部分竖向滚动查看。
     * 只影响展示，不改变队列容量（[BallInboxSettings.resultCapacity]）。
     */
    val visibleRows: Int = FloatBallDefaults.CapsuleVisibleRows,
    /** 收起态行高设置（dp）：胶囊自己的大小，48–72；读请走 [capsuleRowHeightDp]。 */
    val rowHeightDp: Int = FloatBallDefaults.CapsuleRowHeightDp,
    /** 存储原值，读请走 [ballLongPressBehavior]。 */
    val ballLongPress: CapsuleGestureBehavior = CapsuleGestureBehavior.NONE,
    /** 存储原值，读请走 [rowLongPressBehavior]。 */
    val rowLongPress: CapsuleGestureBehavior = CapsuleGestureBehavior.MENU,
    /** 存储原值，读请走 [rowSwipeAwayBehavior]。 */
    val rowSwipeAway: CapsuleGestureBehavior = CapsuleGestureBehavior.IGNORE_ROW,
    /** 存储原值，读请走 [rowSwipeTowardBehavior]。 */
    val rowSwipeToward: CapsuleGestureBehavior = CapsuleGestureBehavior.COLLAPSE,
    /** 收起球拖到底部删除目标松手时清空队列（默认开）。 */
    val dragToDismiss: Boolean = FloatBallDefaults.CapsuleDragToDismiss,
    /** 展开态点胶囊外空白处收起（默认开）。 */
    val closeOnOutsideTap: Boolean = FloatBallDefaults.CapsuleCloseOnOutsideTap,
) {

    /** 生效行高（dp）：夹在 48–72。 */
    val capsuleRowHeightDp: Int
        get() = rowHeightDp.coerceIn(
            FloatBallDefaults.CapsuleRowHeightDpMin,
            FloatBallDefaults.CapsuleRowHeightDpMax,
        )

    /** 生效最大宽度（dp）：夹在 140–400。 */
    val capsuleMaxWidthDp: Int
        get() = maxWidthDp.coerceIn(
            FloatBallDefaults.CapsuleMaxWidthDpMin,
            FloatBallDefaults.CapsuleMaxWidthDpMax,
        )

    /** 结果球长按行为：仅允许 无 / 清空队列 / 管理，其余归 无。 */
    val ballLongPressBehavior: CapsuleGestureBehavior
        get() = ballLongPress.coerceTo(BallLongPressAllowed, CapsuleGestureBehavior.NONE)

    /** 结果行长按行为：仅允许 操作菜单 / 忽略该行 / 无，其余归 操作菜单（现行为）。 */
    val rowLongPressBehavior: CapsuleGestureBehavior
        get() = rowLongPress.coerceTo(ResultRowLongPressAllowed, CapsuleGestureBehavior.MENU)

    /** 结果行背球侧滑行为：仅允许 忽略该行 / 收起胶囊 / 无，其余归 忽略该行（现行为）。 */
    val rowSwipeAwayBehavior: CapsuleGestureBehavior
        get() = rowSwipeAway.coerceTo(RowSwipeAllowed, CapsuleGestureBehavior.IGNORE_ROW)

    /** 结果行向球侧滑行为：集合同上，其余归 收起胶囊（现行为）。 */
    val rowSwipeTowardBehavior: CapsuleGestureBehavior
        get() = rowSwipeToward.coerceTo(RowSwipeAllowed, CapsuleGestureBehavior.COLLAPSE)
}
