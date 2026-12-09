package hunoia.luno.runtime.floatball.inbox

import hunoia.luno.config.model.CapsuleBallPosition
import hunoia.luno.config.model.CapsuleGestureBehavior
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.FloatBallPosition
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.NotificationCapsuleSettings
import hunoia.luno.config.model.ResultCapsuleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [capsuleView] / [capsuleEnabled] / [capsuleBallPosition] 的按来源解析。
 *
 * 锁住两源的公共字段映射，以及语义差异：结果胶囊没有滑掉抑制（恒 0/false）、恒不按应用
 * 分组、开关取决于是否有启用规则。防止以后又有人在窗口 / 服务里各写一份 `when(source)` 漂移。
 */
class CapsuleViewTest {

    private fun settings() = FloatBallSettings(
        notificationCapsule = NotificationCapsuleSettings(
            enabled = true,
            followHand = true,
            visibleRows = 3,
            autoHideMs = 5_000L,
            rowHeightDp = 60,
            idleDimDelayMs = 7_000L,
            dragToDismiss = false,
            closeOnOutsideTap = false,
            groupByApp = false,
            ballLongPress = CapsuleGestureBehavior.CLEAR_QUEUE,
            rowLongPress = CapsuleGestureBehavior.IGNORE_ROW,
            rowSwipeAway = CapsuleGestureBehavior.COLLAPSE,
            rowSwipeToward = CapsuleGestureBehavior.NONE,
            dismissSuppressEnabled = true,
            dismissSuppressMs = 9_000L,
            backgroundColor = ColorSpec.Unset,
            ballColor = ColorSpec.Unset,
            opacityPercent = 42,
            maxWidthDp = 320,
        ),
        resultCapsule = ResultCapsuleSettings(
            followHand = false,
            visibleRows = 2,
            autoHideMs = 4_000L,
            rowHeightDp = 50,
            idleDimDelayMs = 0L,
            dragToDismiss = true,
            closeOnOutsideTap = true,
            ballLongPress = CapsuleGestureBehavior.NONE,
            rowLongPress = CapsuleGestureBehavior.MENU,
            rowSwipeAway = CapsuleGestureBehavior.IGNORE_ROW,
            rowSwipeToward = CapsuleGestureBehavior.COLLAPSE,
            opacityPercent = 77,
            maxWidthDp = 180,
        ),
        notificationBallPosition = CapsuleBallPosition(portrait = FloatBallPosition(x = 0.3f)),
        resultBallPosition = CapsuleBallPosition(landscape = FloatBallPosition(x = 0.7f)),
    )

    @Test
    fun notificationViewMapsAllFields() {
        val view = settings().capsuleView(BallSource.NOTIFICATION)
        assertEquals(BallSource.NOTIFICATION, view.source)
        assertTrue(view.followHand)
        assertEquals(3, view.visibleRows)
        assertEquals(5_000L, view.autoHideMs)
        assertEquals(60, view.capsuleRowHeightDp)
        assertEquals(7_000L, view.idleDimDelayMs)
        assertFalse(view.dragToDismiss)
        assertFalse(view.closeOnOutsideTap)
        assertFalse(view.groupByApp)
        assertEquals(CapsuleGestureBehavior.CLEAR_QUEUE, view.ballLongPressBehavior)
        assertEquals(CapsuleGestureBehavior.IGNORE_ROW, view.rowLongPressBehavior)
        assertEquals(CapsuleGestureBehavior.COLLAPSE, view.rowSwipeAwayBehavior)
        assertEquals(CapsuleGestureBehavior.NONE, view.rowSwipeTowardBehavior)
        assertEquals(9_000L, view.dismissSuppressMs)
        assertTrue(view.dismissSuppressEnabled)
        // 球色、底色不透明度、最大宽度按来源各读各的。
        assertEquals(42, view.opacityPercent)
        assertEquals(320, view.maxWidthDp)
    }

    @Test
    fun resultViewZeroesSuppressionAndGrouping() {
        val view = settings().capsuleView(BallSource.RESULT)
        assertEquals(BallSource.RESULT, view.source)
        assertFalse(view.followHand)
        assertEquals(2, view.visibleRows)
        assertEquals(4_000L, view.autoHideMs)
        assertEquals(50, view.capsuleRowHeightDp)
        assertEquals(0L, view.idleDimDelayMs)
        assertTrue(view.dragToDismiss)
        assertTrue(view.closeOnOutsideTap)
        // 结果胶囊没有「按应用分组」与「滑掉抑制」：无论如何都收敛到 false / 0。
        assertFalse(view.groupByApp)
        assertEquals(0L, view.dismissSuppressMs)
        assertFalse(view.dismissSuppressEnabled)
        // 底色不透明度与最大宽度各源独立：结果胶囊读自己的 77 / 180，不跟通知胶囊。
        assertEquals(77, view.opacityPercent)
        assertEquals(180, view.maxWidthDp)
    }

    @Test
    fun enabledFollowsSourceSemantics() {
        val s = settings()
        assertTrue(s.capsuleEnabled(BallSource.NOTIFICATION, hasEnabledRules = false))
        assertTrue(s.capsuleEnabled(BallSource.RESULT, hasEnabledRules = true))
        assertFalse(s.capsuleEnabled(BallSource.RESULT, hasEnabledRules = false))
    }

    @Test
    fun maxWidthIsClamped() {
        // 手改数据 / 旧备份越界：读时夹到 140–400dp。
        val s = settings()
        val wide = s.copy(notificationCapsule = s.notificationCapsule.copy(maxWidthDp = 999))
        val narrow = s.copy(resultCapsule = s.resultCapsule.copy(maxWidthDp = 1))
        assertEquals(400, wide.capsuleView(BallSource.NOTIFICATION).maxWidthDp)
        assertEquals(140, narrow.capsuleView(BallSource.RESULT).maxWidthDp)
    }

    @Test
    fun ballPositionFollowsSource() {
        val s = settings()
        assertEquals(0.3f, s.capsuleBallPosition(BallSource.NOTIFICATION).position(landscape = false)!!.x, 0.0001f)
        assertEquals(0.7f, s.capsuleBallPosition(BallSource.RESULT).position(landscape = true)!!.x, 0.0001f)
    }
}
