package hunoia.luno.home

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.records.ledger.LedgerDataTransfer
import hunoia.luno.records.ledger.LedgerDataTransferMenuItems
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.design.R as DesignR
import hunoia.luno.records.R as RecordsR

/**
 * 记账页顶栏动作：搜索 / `⋮`（分类 + 资产 + 导入 / 导出）。
 *
 * 分类与资产是二级管理入口，导入 / 导出是低频数据操作，按 §3.2 第 12 条收进 overflow；
 * 资产面板仍保留左滑手势，`⋮` 只是给不知道手势的人一条显式入口。
 */
@Composable
internal fun LedgerTopBarActions(
    onSearch: () -> Unit,
    onCategories: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenAssets: () -> Unit,
    dataTransfer: LedgerDataTransfer,
) {
    PressIconButton(onClick = onSearch) {
        Icon(
            imageVector = LunoIcons.Search.vector,
            contentDescription = stringResource(RecordsR.string.ledger_search_hint),
        )
    }
    val menuState = rememberLunoMenuState()
    LunoMenuIconButton(
        state = menuState,
        icon = LunoIcons.MoreVert,
        contentDescription = stringResource(DesignR.string.more_options),
    )
    LunoDropdownMenu(state = menuState) {
        LunoDropdownMenuItem(
            text = stringResource(RecordsR.string.ledger_categories_title),
            leadingIcon = { Icon(LunoIcons.Category.vector, contentDescription = null) },
            onClick = onCategories,
        )
        LunoDropdownMenuItem(
            text = stringResource(RecordsR.string.ledger_rules_title),
            leadingIcon = { Icon(LunoIcons.Repeat.vector, contentDescription = null) },
            onClick = onOpenRules,
        )
        LunoDropdownMenuItem(
            text = stringResource(RecordsR.string.ledger_open_assets),
            leadingIcon = { Icon(LunoIcons.AccountBalanceWallet.vector, contentDescription = null) },
            onClick = onOpenAssets,
        )
        LedgerDataTransferMenuItems(dataTransfer)
    }
}
