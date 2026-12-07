package hunoia.luno.records.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.component.sheet.DialogScrim
import hunoia.luno.ui.theme.LedgerSwipeToAssetsThreshold

/**
 * 资产面板的宿主层：跟手 scrim + 面板（ui-guidelines §5.1「页内全宽覆盖面板」）。
 *
 * 由 app 层挂在 `LunoPage(floatingContent = …)`：该槽在悬浮顶栏与 dock 之后组合，
 * z 序天然压过两者，面板才能整层盖住页面。
 *
 * 进度只在 `graphicsLayer`（绘制期）读取，拖动 / 动画逐帧不触发重组；组合期只看
 * [LedgerAssetsPanelController.visible]（拉开始 / 收回播完止各翻一次）。
 *
 * @param controller 编排器（宿主创建、由 [LedgerTabContent] 驱动开合）。
 */
@Composable
fun LedgerAssetsOverlay(
    controller: LedgerAssetsPanelController,
    onManageAccounts: () -> Unit,
    onOpenAccount: (String) -> Unit,
) {
    if (!controller.visible) return
    val scope = rememberCoroutineScope()
    val panelWidthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }
    // scrim 透明度跟随进度（绘制期读，不重组）：拉开时淡入、收回时淡出。
    DialogScrim(
        modifier = Modifier.graphicsLayer { alpha = controller.progress },
        onClick = { controller.close(scope = scope) },
    )
    LedgerAssetsPanel(
        progress = { controller.progress },
        onDrag = { delta -> controller.drag(delta, panelWidthPx) },
        onSettle = { closed -> controller.settle(!closed, scope) },
        onClose = { controller.close(scope = scope) },
        onManageAccounts = onManageAccounts,
        onOpenAccount = onOpenAccount,
    )
}

/**
 * 资产面板（页内全宽覆盖层）：左滑跟手从右缘滑入，盖住记账主页；不进导航栈
 * （`LedgerAssets` 路由已删）。
 *
 * - **跟手**：`translationX = (1 − 进度) × 宽`，进度在 `graphicsLayer` 里读——拖动
 *   与动画逐帧只改层属性，不重组列表。
 * - **内容 = 标准 Luno 页**：[LedgerAssetsScreen]（`LunoPage` 模板）——顶栏、DSL 列表、
 *   底栏让位全走模板，覆盖层不自带第二份内容实现。面板全开盖住旧页后自己是当前屏，
 *   页面 haze source 自洽（§1 第 7 条）。
 * - **关闭**：面板内右滑跟手收回 / 点顶栏返回 / 点 scrim / 系统返回键（`BackHandler`）。
 * - 账户编辑在「分类与账户」页；面板内点账户行进账户详情（真二级页，走导航）。
 *
 * @param progress 面板进度 0..1（0 = 全关，1 = 全开）；只应在绘制期读取。
 * @param onDrag 关闭手势的本帧横移回调（px，右滑为正）；宿主写回进度。
 * @param onSettle 关闭手势松手结算：true = 收回，false = 弹回全开。
 */
@Composable
fun LedgerAssetsPanel(
    progress: () -> Float,
    onDrag: (Float) -> Unit,
    onSettle: (Boolean) -> Unit,
    onClose: () -> Unit,
    onManageAccounts: () -> Unit,
    onOpenAccount: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val density = LocalDensity.current
    val thresholdPx = with(density) { LedgerSwipeToAssetsThreshold.toPx() }
    var dragAmount by remember { mutableFloatStateOf(0f) }
    // 同主页手势：回调用 rememberUpdatedState，pointerInput 的 key 只放稳定值，
    // 否则拖动中一次重组（新 lambda 实例）就会重启手势、把进行中的拖动取消掉。
    val currentDrag by rememberUpdatedState(onDrag)
    val currentSettle by rememberUpdatedState(onSettle)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                // p=1 完全滑入盖住页面，p=0 全部推出右缘：从右缘跟手滑入。
                translationX = (1f - progress()) * size.width
            }
            .pointerInput(thresholdPx) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAmount = 0f },
                    onDragCancel = {
                        dragAmount = 0f
                        currentSettle(false)
                    },
                    onDragEnd = {
                        currentSettle(dragAmount >= thresholdPx)
                        dragAmount = 0f
                    },
                    onHorizontalDrag = { change, amount ->
                        // 只接管右滑（收回方向）；左滑在面板内没有语义，不抢。
                        if (amount > 0f) {
                            change.consume()
                            dragAmount += amount
                            currentDrag(amount)
                        }
                    },
                )
            },
    ) {
        LedgerAssetsScreen(
            onBack = onClose,
            onManageAccounts = onManageAccounts,
            onOpenAccount = onOpenAccount,
        )
    }
}
