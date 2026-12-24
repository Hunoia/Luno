package hunoia.luno.records.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryError
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.categoriesByRecency
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.input.WheelColumn
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.lunoMenuTrigger
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.SheetDetent
import hunoia.luno.ui.icon.BankLogos
import hunoia.luno.ui.icon.BrandIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.BadgeIconSize
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.tnum
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** 记账 sheet 的一次性几何：账户行 / 分类格 / 备注 chip 的固定尺寸。 */
private val EntryAccountRowVerticalPadding = 14.dp
private val EntryCategoryCellVerticalPadding = 10.dp
private val EntryChipHorizontalPadding = 14.dp
private val EntryNoteChipMaxWidth = 140.dp

/**
 * 记一笔 / 编辑记录：底部弹层（大档）。
 *
 * 结构：顶部收/支/转账 → 中间可滚动分类（转账为账户选择）→ 底部固定金额 + 备注 + chip + 自绘键盘。
 * 金额不弹系统 IME；备注仍走文本弹窗（文本输入无法自绘）。
 */
@Composable
fun LedgerEntrySheet(
    editing: LedgerEntry?,
    onDismissRequest: () -> Unit,
    initialDraft: LedgerEntryDraft? = null,
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val accounts = config.activeAccounts()
    var draft by rememberSaveable(editing?.id, stateSaver = LedgerEntryDraftSaver) {
        mutableStateOf(
            editing?.let(LedgerEntryDraft::fromEntry)
                ?: initialDraft
                ?: LedgerEntryDraft(
                    accountId = accounts.firstOrNull()?.id.orEmpty(),
                    transferAccountId = accounts.getOrNull(1)?.id.orEmpty(),
                ),
        )
    }
    var noteExpanded by remember { mutableStateOf(false) }
    var dateExpanded by remember { mutableStateOf(false) }
    var dateDraft by remember { mutableStateOf<Long?>(null) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val noteFocusRequester = remember { FocusRequester() }

    LaunchedEffect(noteExpanded) {
        if (noteExpanded) runCatching { noteFocusRequester.requestFocus() }
    }

    fun toggleDate() {
        if (dateExpanded) {
            dateDraft?.let { draft = draft.copy(occurredEpochDay = it) }
            dateDraft = null
            dateExpanded = false
        } else {
            noteExpanded = false
            dateDraft = null
            dateExpanded = true
        }
    }

    fun toggleNote() {
        if (noteExpanded) {
            draft = draft.copy(note = draft.note.trim())
            noteExpanded = false
        } else {
            if (dateExpanded) {
                dateDraft?.let { draft = draft.copy(occurredEpochDay = it) }
                dateDraft = null
                dateExpanded = false
            }
            noteExpanded = true
        }
    }

    // 账户是异步流：首帧可能还没到，此时默认账户为空。到货后补一次默认值，
    // 不覆盖用户已经选过的（只填空）。
    LaunchedEffect(accounts) {
        if (accounts.isEmpty()) return@LaunchedEffect
        if (draft.accountId.isBlank()) draft = draft.copy(accountId = accounts.first().id)
        if (draft.transferAccountId.isBlank()) {
            draft = draft.copy(transferAccountId = (accounts.getOrNull(1) ?: accounts.first()).id)
        }
    }

    // 快记选择器：最近用过的分类前置，减少找分类的成本。
    // 余额调整的预留分类只服务「调整余额」写入，不在手工录入网格里出现（分类管理页仍可见）。
    val categories = config.categoriesByRecency(draft.direction)
        .filterNot { hunoia.luno.config.model.records.LedgerAdjustmentCategories.isAdjustmentCategory(it.id) }

    /** 落库；[afterSave] 在写入完成后执行（关闭弹层 / 清空表单）。 */
    fun save(afterSave: () -> Unit) {
        val error = draft.validate(config)
        if (error != null) {
            errorRes = error.messageRes()
            return
        }
        scope.launch {
            val entry = draft.buildEntry(
                id = editing?.id ?: java.util.UUID.randomUUID().toString(),
                createdAtMillis = editing?.createdAtMillis ?: System.currentTimeMillis(),
            )
            if (editing == null) {
                LedgerCenter.addEntry(entry)
                draft.buildRecurrence(entry)?.let { LedgerCenter.upsertRecurrence(it) }
            } else {
                LedgerCenter.updateEntry(entry)
            }
            afterSave()
        }
    }

    /** 「完成」：保存并关闭。 */
    fun submit() = save { onDismissRequest() }

    /** 「再记」：保存后留在弹层，保留方向 / 分类 / 账户 / 日期，只清金额与备注。 */
    fun submitAndAgain() = save {
        draft = draft.copy(amountText = "", note = "", repeatUnit = null)
        dateExpanded = false
        dateDraft = null
        noteExpanded = false
        errorRes = null
    }

    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(
            if (editing == null) R.string.ledger_add_entry else R.string.ledger_edit_entry,
        ),
        initialDetent = SheetDetent.Large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = SheetContentTopPadding),
        ) {
            DirectionSegment(
                kind = draft.kind,
                direction = draft.direction,
                onSelectKind = { kind ->
                    draft = when (kind) {
                        LedgerEntryKind.TRANSFER -> draft.switchKind(kind).copy(
                            accountId = draft.accountId.ifBlank { accounts.firstOrNull()?.id.orEmpty() },
                            transferAccountId = draft.transferAccountId.ifBlank { accounts.getOrNull(1)?.id.orEmpty() },
                        )

                        LedgerEntryKind.NORMAL -> draft.switchKind(kind)
                    }
                    errorRes = null
                },
                onSelectDirection = {
                    draft = draft.switchDirection(it)
                    errorRes = null
                },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = ListSpacing, bottom = ListSpacing),
                    verticalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    when (draft.kind) {
                        LedgerEntryKind.TRANSFER -> TransferAccountSection(
                            accounts = accounts,
                            fromId = draft.accountId,
                            toId = draft.transferAccountId,
                            onFrom = {
                                draft = draft.copy(accountId = it)
                                errorRes = null
                            },
                            onTo = {
                                draft = draft.copy(transferAccountId = it)
                                errorRes = null
                            },
                        )

                        LedgerEntryKind.NORMAL -> CategoryGrid(
                            categories = categories,
                            selectedId = draft.categoryId,
                            onSelect = {
                                draft = draft.copy(categoryId = it)
                                errorRes = null
                            },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = ListSpacing, bottom = ListSpacing),
                verticalArrangement = Arrangement.spacedBy(ListSpacing),
            ) {
                AmountAndNoteRow(
                    amountText = draft.amountText,
                    kind = draft.kind,
                    direction = draft.direction,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RowTrailingGap),
                ) {
                    LedgerChip(
                        label = formatShortDate(LocalDate.ofEpochDay(draft.occurredEpochDay)),
                        icon = LunoIcons.DateRange,
                        onClick = ::toggleDate,
                    )
                    if (draft.kind == LedgerEntryKind.NORMAL) {
                        AccountChip(
                            label = stringResource(R.string.ledger_account),
                            selected = accounts.firstOrNull { it.id == draft.accountId },
                            accounts = accounts,
                            onSelect = {
                                draft = draft.copy(accountId = it)
                                errorRes = null
                            },
                        )
                    }
                    if (editing == null) {
                        RepeatChip(
                            selected = draft.repeatUnit,
                            onSelect = { draft = draft.copy(repeatUnit = it) },
                        )
                    }
                    NoteChip(note = draft.note, onClick = ::toggleNote)
                }

                if (dateExpanded) {
                    LedgerDateWheels(
                        initialEpochDay = draft.occurredEpochDay,
                        onSelectionChange = { dateDraft = it },
                    )
                }
                if (noteExpanded) {
                    LunoDialogField(
                        value = draft.note,
                        onValueChange = { draft = draft.copy(note = it.take(hunoia.luno.config.model.records.LedgerMaxNoteLength)) },
                        label = stringResource(R.string.ledger_note),
                        placeholder = stringResource(R.string.ledger_note_hint),
                        singleLine = false,
                        minLines = 2,
                        focusRequester = noteFocusRequester,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                draft = draft.copy(note = draft.note.trim())
                                noteExpanded = false
                            },
                        ),
                    )
                }

                errorRes?.let { res ->
                    Text(
                        text = stringResource(res),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = TileInnerPadding),
                    )
                }

                LedgerAmountPad(
                    onKey = {
                        draft = draft.press(it)
                        errorRes = null
                    },
                    onDone = { submit() },
                    onAgain = { submitAndAgain() },
                    // 编辑已有记录没有「再记下半笔」的语义，禁用避免误触。
                    againEnabled = editing == null,
                )
            }
        }
    }
}

/** 记账日期滚轮（sheet 内联）：日期一列，可选范围截至今天。 */
@Composable
private fun LedgerDateWheels(
    initialEpochDay: Long,
    onSelectionChange: (Long) -> Unit,
) {
    val resources = LocalResources.current
    val zone = remember { ZoneId.systemDefault() }
    val todayEpochDay = remember { LocalDate.now(zone).toEpochDay() }
    val minDay = LedgerDateMinEpochDay
    val seed = initialEpochDay.coerceIn(minDay, todayEpochDay)
    var day by rememberSaveable(initialEpochDay) { mutableLongStateOf(seed) }
    val days = remember(minDay, todayEpochDay) { (minDay..todayEpochDay).toList() }
    val todayLabel = resources.getString(R.string.todo_reminder_day_today)
    val dayLabel: (Long) -> String = remember(resources, todayEpochDay, todayLabel) {
        { epochDay ->
            if (epochDay == todayEpochDay) {
                todayLabel
            } else {
                val date = LocalDate.ofEpochDay(epochDay)
                resources.getString(R.string.todo_reminder_day_date, date.monthValue, date.dayOfMonth)
            }
        }
    }
    LaunchedEffect(day) { onSelectionChange(day) }
    key(initialEpochDay) {
        WheelColumn(
            values = days,
            initialIndex = (day - minDay).coerceIn(0L, days.lastIndex.toLong()).toInt(),
            onSelected = { day = days[it] },
            label = dayLabel,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 记账日期滚轮下限：足够覆盖历史补录，不限制未来以外的正常记账日期。 */
private val LedgerDateMinEpochDay = LocalDate.of(2000, 1, 1).toEpochDay()

/** 收 / 支 / 转账三段。 */
@Composable
private fun DirectionSegment(
    kind: LedgerEntryKind,
    direction: LedgerDirection,
    onSelectKind: (LedgerEntryKind) -> Unit,
    onSelectDirection: (LedgerDirection) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = kind == LedgerEntryKind.NORMAL && direction == LedgerDirection.EXPENSE,
            onClick = {
                if (kind != LedgerEntryKind.NORMAL) onSelectKind(LedgerEntryKind.NORMAL)
                onSelectDirection(LedgerDirection.EXPENSE)
            },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
        ) { Text(stringResource(R.string.ledger_expense)) }
        SegmentedButton(
            selected = kind == LedgerEntryKind.NORMAL && direction == LedgerDirection.INCOME,
            onClick = {
                if (kind != LedgerEntryKind.NORMAL) onSelectKind(LedgerEntryKind.NORMAL)
                onSelectDirection(LedgerDirection.INCOME)
            },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
        ) { Text(stringResource(R.string.ledger_income)) }
        SegmentedButton(
            selected = kind == LedgerEntryKind.TRANSFER,
            onClick = { onSelectKind(LedgerEntryKind.TRANSFER) },
            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
        ) { Text(stringResource(R.string.ledger_transfer)) }
    }
}

/** 转账：转出 / 转入账户两行。 */
@Composable
private fun TransferAccountSection(
    accounts: List<LedgerDefinition>,
    fromId: String,
    toId: String,
    onFrom: (String) -> Unit,
    onTo: (String) -> Unit,
) {
    val from = accounts.firstOrNull { it.id == fromId }
    val to = accounts.firstOrNull { it.id == toId }
    Column(verticalArrangement = Arrangement.spacedBy(RowTrailingGap)) {
        AccountRow(
            title = stringResource(R.string.ledger_transfer_from),
            account = from,
            accounts = accounts,
            onSelect = onFrom,
        )
        AccountRow(
            title = stringResource(R.string.ledger_transfer_to),
            account = to,
            accounts = accounts,
            onSelect = onTo,
        )
    }
    Text(
        text = stringResource(R.string.ledger_transfer_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = TileInnerPadding),
    )
}

@Composable
private fun AccountRow(
    title: String,
    account: LedgerDefinition?,
    accounts: List<LedgerDefinition>,
    onSelect: (String) -> Unit,
) {
    val menuState = rememberLunoMenuState()
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SmallShape)
                .background(cardSurfaceColor())
                .lunoMenuTrigger(menuState)
                .padding(horizontal = CardContentHorizontalPadding, vertical = EntryAccountRowVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RowLeadingGap),
        ) {
            ledgerIconRender(account?.let { ledgerIcon(it) } ?: LunoIcons.AccountBalanceWallet).let { render ->
                Icon(
                    imageVector = render.vector,
                    contentDescription = null,
                    tint = render.tint(MaterialTheme.colorScheme.onSurfaceVariant),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = account?.name ?: stringResource(R.string.ledger_account_required),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LunoDropdownMenu(state = menuState) {
            accounts.forEach { item ->
                LunoDropdownMenuItem(
                    text = item.name,
                    onClick = { onSelect(item.id) },
                    leadingIcon = { LedgerMenuIcon(ledgerIcon(item)) },
                )
            }
        }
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
    Column(verticalArrangement = Arrangement.spacedBy(RowTrailingGap)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RowTrailingGap),
            ) {
                row.forEach { definition ->
                    val selected = definition.id == selectedId
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(SmallShape)
                            .background(if (selected) scheme.primaryContainer else cardSurfaceColor())
                            .pressClickable { onSelect(definition.id) }
                            .padding(vertical = EntryCategoryCellVerticalPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
                    ) {
                        ledgerIconRender(ledgerIcon(definition)).let { render ->
                            Icon(
                                imageVector = render.vector,
                                contentDescription = null,
                                tint = render.tint(if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant),
                            )
                        }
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

/** 金额大号显示（整行独占；备注在下面的 chip 行）；支持加减表达式，小字显示表达式、大字显示结果。 */
@Composable
private fun AmountAndNoteRow(
    amountText: String,
    kind: LedgerEntryKind,
    direction: LedgerDirection,
) {
    val scheme = MaterialTheme.colorScheme
    val amountColor = when {
        kind == LedgerEntryKind.TRANSFER -> scheme.onSurface
        direction == LedgerDirection.INCOME -> ledgerIncomeColor()
        else -> ledgerExpenseColor()
    }
    val resultText = amountDisplayText(amountText)
    val hasExpr = amountText.any { it == '+' || it == '-' }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (hasExpr) {
            Text(
                text = amountText,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RowLeadingGap),
        ) {
            Text(
                text = "¥",
                style = MaterialTheme.typography.titleLarge,
                color = amountColor,
            )
            Text(
                text = resultText,
                style = MaterialTheme.typography.headlineSmall.tnum(),
                color = amountColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
        }
    }
}

/** 重复周期 chip：点开下拉选不重复 / 每天 / 每周 / 每月 / 每年。 */
@Composable
private fun RepeatChip(
    selected: hunoia.luno.config.model.records.LedgerRecurrenceUnit?,
    onSelect: (hunoia.luno.config.model.records.LedgerRecurrenceUnit?) -> Unit,
) {
    val menuState = rememberLunoMenuState()
    Box {
        LedgerChip(
            label = selected?.let { ledgerRepeatLabel(it) } ?: stringResource(R.string.ledger_repeat),
            icon = LunoIcons.Repeat,
            menuState = menuState,
        )
        LunoDropdownMenu(state = menuState) {
            LunoDropdownMenuItem(
                text = stringResource(R.string.ledger_repeat_none),
                onClick = { onSelect(null) },
            )
            hunoia.luno.config.model.records.LedgerRecurrenceUnit.entries.forEach { unit ->
                LunoDropdownMenuItem(
                    text = ledgerRepeatLabel(unit),
                    onClick = { onSelect(unit) },
                )
            }
        }
    }
}

/** 备注 chip：与日期/账户同一行，限宽省略，避免长备注把别的内容挤走。 */
@Composable
private fun NoteChip(
    note: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .widthIn(max = EntryNoteChipMaxWidth)
            .clip(CapsuleShape)
            .background(cardSurfaceColor())
            .pressClickable(onClick = onClick)
            .padding(horizontal = EntryChipHorizontalPadding, vertical = CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TileInnerPadding),
    ) {
        Icon(
            imageVector = rememberIconVector(LunoIcons.Edit),
            contentDescription = null,
            modifier = Modifier.size(BadgeIconSize),
            tint = scheme.onSurfaceVariant,
        )
        Text(
            text = note.ifBlank { stringResource(R.string.ledger_note_hint) },
            style = MaterialTheme.typography.labelLarge,
            color = if (note.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 账户 chip：点开下拉选账户。 */
@Composable
private fun AccountChip(
    label: String,
    selected: LedgerDefinition?,
    accounts: List<LedgerDefinition>,
    onSelect: (String) -> Unit,
) {
    val menuState = rememberLunoMenuState()
    Box {
        LedgerChip(
            label = selected?.name ?: label,
            icon = selected?.let { ledgerIcon(it) } ?: LunoIcons.AccountBalanceWallet,
            menuState = menuState,
        )
        LunoDropdownMenu(state = menuState) {
            accounts.forEach { account ->
                LunoDropdownMenuItem(
                    text = account.name,
                    onClick = { onSelect(account.id) },
                    leadingIcon = { LedgerMenuIcon(ledgerIcon(account)) },
                )
            }
        }
    }
}

/** 可点 chip：带 `menuState` 时按下即开下拉（锚点落在 chip 上），否则是普通点击。 */
@Composable
private fun LedgerChip(
    label: String,
    onClick: (() -> Unit)? = null,
    icon: Any? = null,
    menuState: LunoMenuState? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val clickModifier = when {
        menuState != null -> Modifier.lunoMenuTrigger(menuState)
        onClick != null -> Modifier.pressClickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier = Modifier
            .clip(CapsuleShape)
            .background(cardSurfaceColor())
            .then(clickModifier)
            .padding(horizontal = EntryChipHorizontalPadding, vertical = CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TileInnerPadding),
    ) {
        icon?.let {
            ledgerIconRender(it).let { render ->
                Icon(
                    imageVector = render.vector,
                    contentDescription = null,
                    modifier = Modifier.size(BadgeIconSize),
                    tint = render.tint(scheme.onSurfaceVariant),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurface,
        )
    }
}

/** 下拉菜单项前导图标：与列表同一套品牌色 / 主题色着色，主题色跟随菜单项内容色。 */
@Composable
private fun LedgerMenuIcon(icon: Any) {
    val render = ledgerIconRender(icon)
    Icon(
        imageVector = render.vector,
        contentDescription = null,
        tint = render.tint(LocalContentColor.current),
    )
}

/** 记账图标解析：品牌 logo > iconKey 查 `IconPalette` > 空或查不到回退默认（账户 / 分类）。 */
fun ledgerIcon(definition: LedgerDefinition): Any = BankLogos.byKey(definition.iconKey)
    ?: hunoia.luno.actions.icon.IconPalette.byKey(definition.iconKey)
    ?: if (definition.isAccount) LunoIcons.AccountBalanceWallet else LunoIcons.Category

/** 归一化的记账图标渲染参数：矢量 + 着色策略。 */
internal data class LedgerIconRender(
    val vector: ImageVector,
    /** 单色品牌色（Simple Icons / Arcticons 线稿）；null = 无品牌色。 */
    val brandTint: Color? = null,
    /** 矢量自带多色（官方标识）：渲染必须用 `Color.Unspecified`，不能再 tint。 */
    val useOwnColors: Boolean = false,
) {
    /** 渲染 tint：多色 → Unspecified；有品牌色 → 品牌色；否则用调用方给的主题色。 */
    fun tint(theme: Color): Color = when {
        useOwnColors -> Color.Unspecified
        brandTint != null -> brandTint
        else -> theme
    }
}

/** 渲染统一入口：`ledgerIcon` 的结果 → [LedgerIconRender]，选择器 / 列表共用。 */
@Composable
internal fun ledgerIconRender(icon: Any): LedgerIconRender = when (icon) {
    is BrandIcon -> LedgerIconRender(
        vector = icon.vector,
        brandTint = icon.color,
        useOwnColors = icon.ownColors,
    )

    else -> LedgerIconRender(rememberIconVector(icon))
}

private fun LedgerEntryError.messageRes(): Int = when (this) {
    LedgerEntryError.AMOUNT_INVALID -> R.string.ledger_amount_invalid

    LedgerEntryError.CATEGORY_MISSING,
    LedgerEntryError.CATEGORY_DIRECTION_MISMATCH,
    -> R.string.ledger_category_required

    LedgerEntryError.ACCOUNT_MISSING -> R.string.ledger_account_required

    LedgerEntryError.TRANSFER_ACCOUNT_MISSING -> R.string.ledger_transfer_account_required

    LedgerEntryError.TRANSFER_SAME_ACCOUNT -> R.string.ledger_transfer_same_account
}

private val LedgerEntryDraftSaver: Saver<LedgerEntryDraft, Any> = listSaver(
    save = {
        listOf(
            it.kind.name,
            it.direction.name,
            it.amountText,
            it.categoryId,
            it.accountId,
            it.transferAccountId,
            it.note,
            it.occurredEpochDay,
        )
    },
    restore = {
        LedgerEntryDraft(
            kind = LedgerEntryKind.valueOf(it[0] as String),
            direction = LedgerDirection.valueOf(it[1] as String),
            amountText = it[2] as String,
            categoryId = it[3] as String,
            accountId = it[4] as String,
            transferAccountId = it[5] as String,
            note = it[6] as String,
            occurredEpochDay = it[7] as Long,
        )
    },
)
