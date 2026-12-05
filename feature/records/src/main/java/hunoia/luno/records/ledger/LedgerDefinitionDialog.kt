package hunoia.luno.records.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import hunoia.luno.actions.library.IconPaletteStrip
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.records.R
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.lunoMenuTrigger
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor

/**
 * 定义编辑弹窗：名字 + 图标；分类带方向，账户带类型（与可选期初余额）。
 *
 * 分类管理页与账户详情页共用一份。账户详情编辑隐藏期初余额：余额变化统一走「调整余额」，
 * 避免同一个数出现两条修改路径（期初余额仍可在分类与账户页改）。
 */
@Composable
internal fun LedgerDefinitionDialog(
    title: String,
    initialName: String,
    initialIconKey: String,
    defaultIcon: LunoIcon,
    isAccount: Boolean,
    showDirection: Boolean,
    initialDirection: LedgerDirection,
    initialAccountType: LedgerAccountType,
    initialOpeningBalanceMinor: Long,
    onDismissRequest: () -> Unit,
    showOpeningBalance: Boolean = isAccount,
    onConfirm: (
        name: String,
        iconKey: String,
        accountType: LedgerAccountType?,
        openingBalanceMinor: Long,
        direction: LedgerDirection,
    ) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var iconKey by rememberSaveable { mutableStateOf(initialIconKey) }
    var direction by rememberSaveable { mutableStateOf(initialDirection) }
    var accountType by rememberSaveable { mutableStateOf(initialAccountType) }
    var openingText by rememberSaveable {
        mutableStateOf(if (isAccount) formatSignedAmountInput(initialOpeningBalanceMinor) else "0.00")
    }
    val typeMenu = rememberLunoMenuState()
    val directionMenu = rememberLunoMenuState()

    TextInputDialog(
        title = title,
        label = stringResource(R.string.ledger_definition_name),
        initialValue = name,
        requireNonBlank = true,
        onDismissRequest = onDismissRequest,
        onConfirm = {
            val opening = parseSignedAmountMinor(openingText) ?: 0L
            onConfirm(
                it.trim(),
                iconKey,
                accountType.takeIf { _ -> isAccount },
                if (isAccount) opening else 0L,
                direction,
            )
        },
        content = {
            // 与 IconPickerSheet 共用 IconPaletteStrip（§1 单一实现）；内联而非再开弹层（§3.2 一屏一个弹层）。
            IconPaletteStrip(
                selectedKey = iconKey.takeIf { it.isNotBlank() },
                defaultIcon = defaultIcon,
                onSelect = { iconKey = it.orEmpty() },
            )
            if (showDirection) {
                DefinitionMenuRow(
                    title = stringResource(R.string.ledger_direction),
                    value = directionLabel(direction),
                    state = directionMenu,
                    options = listOf(
                        directionLabel(LedgerDirection.EXPENSE) to { direction = LedgerDirection.EXPENSE },
                        directionLabel(LedgerDirection.INCOME) to { direction = LedgerDirection.INCOME },
                    ),
                )
            }
            if (isAccount) {
                DefinitionMenuRow(
                    title = stringResource(R.string.ledger_account_type),
                    value = accountTypeLabel(accountType),
                    state = typeMenu,
                    options = LedgerAccountType.entries.map { type ->
                        accountTypeLabel(type) to { accountType = type }
                    },
                )
                if (showOpeningBalance) {
                    LunoCardInput(
                        value = openingText,
                        onValueChange = { openingText = it.take(12) },
                        label = stringResource(R.string.ledger_opening_balance),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }
        },
    )
}

/** 弹窗里的「标题 + 当前值」下拉行；按下即开（菜单宿主由 AnchoredDialog 提供）。 */
@Composable
private fun DefinitionMenuRow(
    title: String,
    value: String,
    state: LunoMenuState,
    options: List<Pair<String, () -> Unit>>,
) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SmallShape)
                .background(cardSurfaceColor())
                .lunoMenuTrigger(state)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LunoDropdownMenu(state = state) {
            options.forEach { (label, onClick) ->
                LunoDropdownMenuItem(text = label, onClick = onClick)
            }
        }
    }
}

@Composable
private fun directionLabel(direction: LedgerDirection): String = stringResource(
    if (direction == LedgerDirection.INCOME) R.string.ledger_income else R.string.ledger_expense,
)
