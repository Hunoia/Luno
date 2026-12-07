package hunoia.luno.ui.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import hunoia.luno.records.ledger.LedgerAssetsPanelController
import hunoia.luno.records.ledger.LedgerTabContent
import java.time.YearMonth

/**
 * 记账 tab 的挂载点（从 HomeScreen 按文件体量门禁拆出）：请求转发 + 资产面板编排器透传。
 *
 * 面板本体不在这里画——它要盖过悬浮顶栏 / dock，由宿主的 `LunoPage(floatingContent)`
 * 槽渲染（见 [hunoia.luno.records.ledger.LedgerAssetsOverlay]）。
 */
@Composable
internal fun LedgerTabEntry(
    modifier: Modifier = Modifier,
    panel: LedgerAssetsPanelController,
    addRequest: Int,
    onAddRequestHandled: () -> Unit,
    searchRequest: Int,
    onSearchRequestHandled: () -> Unit,
    searchActive: Boolean,
    onSearchActiveChange: (Boolean) -> Unit,
    onOpenStats: (YearMonth) -> Unit,
    onOpenAccount: (String) -> Unit,
    onManageAccounts: () -> Unit,
    state: LazyListState,
    undoBarBottomInset: Dp,
) = LedgerTabContent(
    modifier = modifier,
    panel = panel,
    addRequest = addRequest,
    onAddRequestHandled = onAddRequestHandled,
    searchRequest = searchRequest,
    onSearchRequestHandled = onSearchRequestHandled,
    searchActive = searchActive,
    onSearchActiveChange = onSearchActiveChange,
    onOpenStats = onOpenStats,
    onOpenAccount = onOpenAccount,
    onManageAccounts = onManageAccounts,
    state = state,
    undoBarBottomInset = undoBarBottomInset,
)

/**
 * 资产面板的 floatingContent 槽内容：调用点保持一行。
 * [tabActive] 为 false（不在记账 tab）时面板必须收起，避免切 tab 后覆盖层残留。
 */
@Composable
internal fun LedgerAssetsFloatingContent(
    controller: LedgerAssetsPanelController,
    tabActive: Boolean,
    onManageAccounts: () -> Unit,
    onOpenAccount: (String) -> Unit,
) {
    LaunchedEffect(tabActive) {
        if (!tabActive) controller.close(instant = true)
    }
    hunoia.luno.records.ledger.LedgerAssetsOverlay(
        controller = controller,
        onManageAccounts = onManageAccounts,
        onOpenAccount = onOpenAccount,
    )
}
