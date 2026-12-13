package hunoia.luno.records.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import hunoia.luno.actions.library.IconPickerContent
import hunoia.luno.actions.library.PaletteExtraIcon
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.records.R
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.lunoMenuTrigger
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.BankLogos
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor

/**
 * 定义编辑弹层：名字 + 图标；分类带方向，账户带类型（与可选期初余额）。
 *
 * 分类管理页与账户详情页共用一份。账户详情编辑隐藏期初余额：余额变化统一走「调整余额」，
 * 避免同一个数出现两条修改路径（期初余额仍可在分类与账户页改）。
 *
 * 底部 sheet 不显示标题（延续“标题去掉”），保存走顶部 ✓；表单字段在上、图标网格（含品牌行）
 * 在下，复用 [IconPickerContent]——输入框同时过滤图标 / 充当文字候选，不另开第二层弹窗。
 */
@Composable
internal fun LedgerDefinitionDialog(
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
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var iconKey by rememberSaveable(initialIconKey) { mutableStateOf(initialIconKey) }
    var direction by rememberSaveable(initialDirection) { mutableStateOf(initialDirection) }
    var accountType by rememberSaveable(initialAccountType) { mutableStateOf(initialAccountType) }
    var openingText by rememberSaveable(initialOpeningBalanceMinor) {
        mutableStateOf(if (isAccount) formatSignedAmountInput(initialOpeningBalanceMinor) else "0.00")
    }
    val typeMenu = rememberLunoMenuState()
    val directionMenu = rememberLunoMenuState()
    // 品牌 logo 只给账户（分类选银行 logo 不成立）；key 落盘，渲染由 ledgerIcon 解析。
    val brandIcons = remember {
        // 传整个 BrandIcon：IconChoice 读取它自带的官方品牌色（Simple Icons hex）。
        BankLogos.all.map { PaletteExtraIcon(it.key, it.label, it) }
    }
    val canSave = name.isNotBlank()

    fun save() {
        if (!canSave) return
        val opening = parseSignedAmountMinor(openingText) ?: 0L
        onConfirm(
            name.trim(),
            iconKey,
            accountType.takeIf { _ -> isAccount },
            if (isAccount) opening else 0L,
            direction,
        )
    }

    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = "",
        actions = {
            LunoIconButton(
                icon = LunoIcons.Check,
                contentDescription = stringResource(hunoia.luno.design.R.string.save),
                enabled = canSave,
                onClick = { save() },
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            LunoDialogField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.ledger_definition_name),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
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
                    LunoDialogField(
                        value = openingText,
                        onValueChange = { openingText = it.take(12) },
                        label = stringResource(R.string.ledger_opening_balance),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            }
            IconPickerContent(
                selectedKey = iconKey.takeIf { it.isNotBlank() },
                defaultIcon = defaultIcon,
                onSelect = { iconKey = it.orEmpty() },
                leadingIcons = if (isAccount) brandIcons else emptyList(),
            )
        }
    }
}

/** 弹窗里的「标题 + 当前值」下拉行；按下即开（菜单宿主由 LunoSheet 提供）。 */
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
                .padding(horizontal = CardContentHorizontalPadding, vertical = ListItemVerticalPadding),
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
