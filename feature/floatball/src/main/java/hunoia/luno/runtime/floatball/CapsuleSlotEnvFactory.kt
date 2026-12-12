package hunoia.luno.runtime.floatball

import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.runtime.floatball.inbox.BallSource
import hunoia.luno.runtime.floatball.inbox.CapsuleSlotEnv
import hunoia.luno.runtime.floatball.inbox.capsuleEnabled
import hunoia.luno.runtime.floatball.inbox.capsuleView

/**
 * 槽位设置快照的组装（从 [FloatBallService] 抽出，避免服务文件继续变胖）。
 *
 * 结果胶囊没有自己的开关：有启用中的识别规则，或场景里配了条件胶囊，就允许出窗。
 */
internal fun buildCapsuleSlotEnv(
    source: BallSource,
    settings: FloatBallSettings,
    recognition: RecognitionSettings,
    visibility: ButtonVisibilitySettings,
): CapsuleSlotEnv {
    val view = settings.capsuleView(source)
    val hasRecognitionRules = recognition.rules.any { it.enabled && it.isValid }
    val enabled = settings.capsuleEnabled(source, hasRecognitionRules || hasSceneCapsule(visibility))
    return CapsuleSlotEnv(
        source = source,
        enabled = enabled,
        followHandEnabled = view.followHand,
        autoHideMs = view.autoHideMs,
        visibleRows = view.visibleRows,
        // 颜色不走这里：窗口按来源读 `capsuleView(source)` 的「球颜色 / 胶囊背景色」，
        // 两套设置各自独立（合成进 colorSpec 会把球色覆盖掉）。
        windowSettings = settings,
        rowLongPress = view.rowLongPressBehavior,
        rowSwipeAway = view.rowSwipeAwayBehavior,
        rowSwipeToward = view.rowSwipeTowardBehavior,
        ballLongPressBehavior = view.ballLongPressBehavior,
        capsuleRowHeightDp = view.capsuleRowHeightDp,
        sizeDp = settings.sizeDp,
        dismissSuppressMs = view.dismissSuppressMs,
        dismissSuppressEnabled = view.dismissSuppressEnabled,
        dragToDismiss = view.dragToDismiss,
        closeOnOutsideTap = view.closeOnOutsideTap,
        groupByApp = view.groupByApp,
    )
}
