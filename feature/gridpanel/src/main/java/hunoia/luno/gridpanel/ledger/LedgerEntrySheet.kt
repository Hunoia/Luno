package hunoia.luno.gridpanel.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.LedgerDefinition
import hunoia.luno.config.model.LedgerDirection
import hunoia.luno.config.model.LedgerEntry
import hunoia.luno.config.model.LedgerMaxNoteLength
import hunoia.luno.domain.gridpanel.LedgerCenter
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * 记一笔 / 编辑记录：底部弹层。
 *
 * 金额优先三步完：进门即数字键盘（金额输入自动聚焦）→ 点分类 → 右上 ✓ 保存；
 * 方向用分段控件切（收 / 支），切向清空已选分类（两列分类互不复用）。
 */
@Composable
fun LedgerEntrySheet(
    month: YearMonth,
    editing: LedgerEntry?,
    onDismissRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    var direction by rememberSaveable {
        mutableStateOf(editing?.direction ?: LedgerDirection.EXPENSE)
    }
    var amountText by rememberSaveable {
        mutableStateOf(editing?.let { formatAmountInput(it.amountMinor) } ?: "")
    }
    var categoryId by rememberSaveable { mutableStateOf(editing?.categoryId.orEmpty()) }
    var paymentId by rememberSaveable { mutableStateOf(editing?.paymentMethodId.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(editing?.note.orEmpty()) }
    var dateEpochDay by rememberSaveable {
        mutableStateOf(editing?.occurredEpochDay ?: LocalDate.now().toEpochDay())
    }
    var showNoteEditor by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    val categories = config.activeCategories(direction)
    val payments = config.activePayments()

    fun submit() {
        val amountMinor = parseAmountInput(amountText)
        if (amountMinor == null || amountMinor <= 0L) {
            errorRes = R.string.ledger_amount_invalid
            return
        }
        if (categoryId.isBlank()) {
            errorRes = R.string.ledger_category_required
            return
        }
        scope.launch {
            val base = editing ?: LedgerEntry(
                direction = direction,
                amountMinor = 0L,
                categoryId = categoryId,
                occurredEpochDay = dateEpochDay,
            )
            val entry = base.copy(
                direction = direction,
                amountMinor = amountMinor,
                categoryId = categoryId,
                paymentMethodId = paymentId.takeIf { it.isNotBlank() },
                occurredEpochDay = dateEpochDay,
                note = note.trim(),
            )
            if (editing == null) LedgerCenter.addEntry(entry) else LedgerCenter.updateEntry(entry)
            onDismissRequest()
        }
    }

    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(
            if (editing == null) R.string.ledger_add_entry else R.string.ledger_edit_entry,
        ),
        actions = {
            Icon(
                imageVector = LunoIcons.Check.vector,
                contentDescription = stringResource(R.string.ledger_save),
                modifier = Modifier
                    .clip(CapsuleShape)
                    .pressClickable { submit() }
                    .padding(6.dp),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = ListSpacing),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            // 方向分段（二选一）：设置值一律走下拉，但这里是录入口的互斥开关，
            // 与趋势筛选 chip 同属「过滤器/切换器」，用官方 SegmentedButton。
            DirectionSegment(
                direction = direction,
                onSelect = {
                    if (it != direction) {
                        direction = it
                        categoryId = ""
                    }
                },
            )

            hunoia.luno.ui.component.row.LunoCardInput(
                value = amountText,
                onValueChange = {
                    amountText = it.take(12)
                    errorRes = null
                },
                label = stringResource(R.string.ledger_amount),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )

            CategoryGrid(
                categories = categories,
                selectedId = categoryId,
                onSelect = {
                    categoryId = it
                    errorRes = null
                },
            )

            PaymentRow(
                payments = payments,
                selectedId = paymentId,
                onSelect = { paymentId = it },
            )

            group {
                row(
                    title = stringResource(R.string.ledger_date),
                    subtitle = formatDate(LocalDate.ofEpochDay(dateEpochDay)),
                    onClick = { showDatePicker = true },
                )
                row(
                    title = stringResource(R.string.ledger_note),
                    subtitle = note.ifBlank { "—" },
                    onClick = { showNoteEditor = true },
                )
            }

            errorRes?.let { res ->
                Text(
                    text = stringResource(res),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    if (showDatePicker) {
        LedgerDatePickerDialog(
            initialEpochDay = dateEpochDay,
            maxEpochDay = LocalDate.now().toEpochDay(),
            onDismiss = { showDatePicker = false },
            onConfirm = {
                dateEpochDay = it
                showDatePicker = false
            },
        )
    }

    if (showNoteEditor) {
        TextInputDialog(
            title = stringResource(R.string.ledger_note),
            label = stringResource(R.string.ledger_note),
            initialValue = note,
            onDismissRequest = { showNoteEditor = false },
            onConfirm = {
                note = it.trim().take(LedgerMaxNoteLength)
                showNoteEditor = false
            },
        )
    }
}

/** 收 / 支分段（M3 SegmentedButton，两档）。 */
@Composable
private fun DirectionSegment(
    direction: LedgerDirection,
    onSelect: (LedgerDirection) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = direction == LedgerDirection.EXPENSE,
            onClick = { onSelect(LedgerDirection.EXPENSE) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        ) { Text(stringResource(R.string.ledger_expense)) }
        SegmentedButton(
            selected = direction == LedgerDirection.INCOME,
            onClick = { onSelect(LedgerDirection.INCOME) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        ) { Text(stringResource(R.string.ledger_income)) }
    }
}

/** 分类网格：图标 + 名字，一行四格；选中态 primaryContainer。 */
@Composable
private fun CategoryGrid(
    categories: List<LedgerDefinition>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rows = categories.chunked(4)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.forEach { definition ->
                    val selected = definition.id == selectedId
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(SmallShape)
                            .background(if (selected) scheme.primaryContainer else cardSurfaceColor())
                            .pressClickable { onSelect(definition.id) }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = rememberIconVector(ledgerIcon(definition)),
                            contentDescription = null,
                            tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                        Text(
                            text = definition.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 支付方式横滚行：首格恒为「不填」。 */
@Composable
private fun PaymentRow(
    payments: List<LedgerDefinition>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LedgerChip(
            label = stringResource(R.string.ledger_payment_none),
            selected = selectedId.isBlank(),
            onClick = { onSelect("") },
        )
        payments.forEach { payment ->
            LedgerChip(
                label = payment.name,
                icon = rememberIconVector(ledgerIcon(payment)),
                selected = payment.id == selectedId,
                onClick = { onSelect(payment.id) },
            )
        }
    }
}

@Composable
private fun LedgerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(CapsuleShape)
            .background(if (selected) scheme.primaryContainer else cardSurfaceColor())
            .pressClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        )
    }
}

/** 记账图标解析：iconKey 查 `IconPalette`；空或查不到回退默认（支付方式 / 分类）。 */
fun ledgerIcon(definition: LedgerDefinition): LunoIcon = hunoia.luno.actions.icon.IconPalette.byKey(definition.iconKey)
    ?: if (definition.isPayment) LunoIcons.Payments else LunoIcons.Category

/** 「1234.56」→ 123456 分；非法或负数输入返回 null。 */
fun parseAmountInput(text: String): Long? = text.trim().takeIf { it.isNotEmpty() }
    ?.toBigDecimalOrNull()
    ?.takeIf { it.signum() >= 0 }
    ?.movePointRight(2)
    ?.setScale(0, java.math.RoundingMode.HALF_UP)
    ?.longValueExact()

/** 分 → 输入框文本（编辑回填）。 */
fun formatAmountInput(amountMinor: Long): String = "${amountMinor / 100}.${(amountMinor % 100).toString().padStart(2, '0')}"

/** epochDay → 「11月30日」。 */
fun formatDate(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"
