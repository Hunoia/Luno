package hunoia.luno.runtime.gesturepanel

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.ui.component.PointerCursor
import kotlinx.coroutines.delay

/**
 * 手势会话的渲染面：动作面板、指针光标。
 *
 * 会话状态机已经搬到 [GestureSessionPipeline]（输入源无关），这里只负责把状态画出来。
 * 输入不从这里进：触钮触摸由 `MotionEventInputSource` 直接投给管线；
 * Shizuku 内核触摸流只服务全屏长按识屏，不经过本容器。
 */
@Composable
fun SideGestureContainer(
    pipeline: GestureSessionPipeline,
    modifier: Modifier = Modifier,
    swipeIndicator: hunoia.luno.config.model.SwipeIndicator = hunoia.luno.config.model.SwipeIndicator(),
    alertLibrary: AlertLibrary = AlertLibrary(),
    onSwipeIndicatorVisibilityChanged: (Boolean) -> Unit = {},
) {
    val actionPanelState = pipeline.actionPanelState
    val pointer = pipeline.pointer

    // 收起方向只在这里处理：缩窗要等淡出结束（缩窗本身由 Coordinator 收 onActionPanelVisibilityChanged）。
    // 面板在这段等待里重新打开会自动取消这次收缩。
    LaunchedEffect(actionPanelState.visible) {
        if (!actionPanelState.visible) {
            delay(ACTION_PANEL_FADE_OUT_MS)
            pipeline.notifyActionPanelHidden()
        }
    }

    if (pointer.isActive) {
        PointerCursor(
            position = pointer.position,
            modifier = modifier,
            settings = pointer.settings,
            clickPulseKey = pointer.clickPulseKey,
        )
    }

    TouchSwipeIndicator(
        pipeline = pipeline,
        indicator = swipeIndicator,
        alertLibrary = alertLibrary,
        onVisibilityChanged = onSwipeIndicatorVisibilityChanged,
    )

    Box(modifier = modifier) {
        ActionPanelMenu(
            actionPanelStyle = pipeline.currentSettings.actionPanelStyle,
            actionPanelState = actionPanelState,
            modifier = Modifier.matchParentSize(),
            gestureSettings = pipeline.currentSettings.gestureSettings,
        )
    }
}
