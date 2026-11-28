package hunoia.luno.gridpanel.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hunoia.luno.gridpanel.GridPanelDragGhost
import hunoia.luno.ui.component.overlay.EdgeActionBarHost

/**
 * 剪贴板部件拖拽动作条：手指拖到屏幕边缘（带宽内）时浮出一排槽位。
 *
 * 外观 / 渲染 / 命中 / 溢出面板全部走 `:ui:design` 的 `EdgeActionBarHost` +
 * `EdgeBarDragState`（与识屏工具条、剪贴板页长按浮卡同一份实现）。本层只把幽灵的
 * 可见槽 / 溢出槽喂给宿主；手势结算在部件卡自己的拖拽节点里。
 */
@Composable
fun ClipboardDragBarLayer(ghost: GridPanelDragGhost, modifier: Modifier = Modifier) {
    if (!ghost.dragActive) return
    EdgeActionBarHost(
        state = ghost.edge,
        visibleSlots = ghost.dragSlots,
        overflowSlots = ghost.overflowSlots,
        modifier = modifier.fillMaxSize(),
    )
}
