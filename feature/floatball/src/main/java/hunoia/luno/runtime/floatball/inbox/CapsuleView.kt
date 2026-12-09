package hunoia.luno.runtime.floatball.inbox

import hunoia.luno.config.model.CapsuleBallPosition
import hunoia.luno.config.model.CapsuleGestureBehavior
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.FloatBallSettings

/**
 * 通知 / 结果两源胶囊的公共只读视图。
 *
 * 两套设置类型（`NotificationCapsuleSettings` / `ResultCapsuleSettings`）字段大多同名同义，
 * 早先各处用 `when(source)` 逐字段搬一遍，窗口与服务各维护一份、容易漂移。这里把「按来源
 * 解析公共字段」收敛到唯一一处：两源的语义差异（结果没有滑掉抑制、恒不按应用分组）也在这里
 * 一档处理，调用方只读 [CapsuleView]，不再自己 `when(source)`。
 *
 * 只放**不依赖识别规则是否启用**的字段；`enabled`（结果胶囊 = 存在启用规则）另走
 * [capsuleEnabled]。
 */
internal data class CapsuleView(
    val source: BallSource,
    val backgroundColor: ColorSpec,
    val ballColor: ColorSpec,
    val followHand: Boolean,
    val visibleRows: Int,
    val autoHideMs: Long,
    val capsuleRowHeightDp: Int,
    val idleDimDelayMs: Long,
    val dragToDismiss: Boolean,
    val closeOnOutsideTap: Boolean,
    val groupByApp: Boolean,
    /** 底色不透明度（百分数，0–100）；只调底色 alpha，文字 / 图标不跟随。 */
    val opacityPercent: Int,
    /** 最大宽度（dp，140–400）：内容仍贴内容，超上限走省略 / 滚动。 */
    val maxWidthDp: Int,
    val ballLongPressBehavior: CapsuleGestureBehavior,
    val rowLongPressBehavior: CapsuleGestureBehavior,
    val rowSwipeAwayBehavior: CapsuleGestureBehavior,
    val rowSwipeTowardBehavior: CapsuleGestureBehavior,
    val dismissSuppressMs: Long,
    val dismissSuppressEnabled: Boolean,
)

/** 按来源解析胶囊公共字段。唯一的 `when(source)`。 */
internal fun FloatBallSettings.capsuleView(source: BallSource): CapsuleView = when (source) {
    BallSource.NOTIFICATION -> notificationCapsule.run {
        CapsuleView(
            source = source,
            backgroundColor = backgroundColor,
            ballColor = ballColor,
            followHand = followHand,
            visibleRows = visibleRows,
            autoHideMs = autoHideMs,
            capsuleRowHeightDp = capsuleRowHeightDp,
            idleDimDelayMs = idleDimDelayMs,
            dragToDismiss = dragToDismiss,
            closeOnOutsideTap = closeOnOutsideTap,
            groupByApp = groupByApp,
            opacityPercent = opacityPercent,
            maxWidthDp = capsuleMaxWidthDp,
            ballLongPressBehavior = ballLongPressBehavior,
            rowLongPressBehavior = rowLongPressBehavior,
            rowSwipeAwayBehavior = rowSwipeAwayBehavior,
            rowSwipeTowardBehavior = rowSwipeTowardBehavior,
            dismissSuppressMs = dismissSuppressMs,
            dismissSuppressEnabled = dismissSuppressEnabled,
        )
    }

    BallSource.RESULT -> resultCapsule.run {
        CapsuleView(
            source = source,
            backgroundColor = backgroundColor,
            ballColor = ballColor,
            followHand = followHand,
            visibleRows = visibleRows,
            autoHideMs = autoHideMs,
            capsuleRowHeightDp = capsuleRowHeightDp,
            idleDimDelayMs = idleDimDelayMs,
            dragToDismiss = dragToDismiss,
            closeOnOutsideTap = closeOnOutsideTap,
            // 结果胶囊没有「按应用分组」，恒不分组。
            groupByApp = false,
            opacityPercent = opacityPercent,
            maxWidthDp = capsuleMaxWidthDp,
            ballLongPressBehavior = ballLongPressBehavior,
            rowLongPressBehavior = rowLongPressBehavior,
            rowSwipeAwayBehavior = rowSwipeAwayBehavior,
            rowSwipeTowardBehavior = rowSwipeTowardBehavior,
            // 结果胶囊没有「滑掉抑制」。
            dismissSuppressMs = 0L,
            dismissSuppressEnabled = false,
        )
    }
}

/**
 * 按来源解析胶囊开关：通知胶囊读自己的 `enabled`；结果胶囊没有开关，存在启用且有效的
 * 识别规则即视为开启（与「有胶囊档结果就会出现」的语义一致）。
 */
internal fun FloatBallSettings.capsuleEnabled(source: BallSource, hasEnabledRules: Boolean): Boolean = if (source == BallSource.NOTIFICATION) notificationCapsule.enabled else hasEnabledRules

/** 按来源取胶囊独立落点（通知球 / 结果球各一份，与悬浮球无关）。 */
internal fun FloatBallSettings.capsuleBallPosition(source: BallSource): CapsuleBallPosition = if (source == BallSource.NOTIFICATION) notificationBallPosition else resultBallPosition
