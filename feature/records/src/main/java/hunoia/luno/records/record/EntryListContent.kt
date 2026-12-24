package hunoia.luno.records.record

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.hapticTick
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryInputMode
import hunoia.luno.config.model.records.EntryRowStatus
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.HabitDot
import hunoia.luno.config.model.records.formatStep
import hunoia.luno.config.model.records.formatValue
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.config.model.records.progressText
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.habit.HabitDayMarkIcon
import hunoia.luno.records.habit.HabitDayPalette
import hunoia.luno.records.habit.HabitProgressArc
import hunoia.luno.records.habit.borderColor
import hunoia.luno.records.habit.fillColor
import hunoia.luno.records.habit.habitDayPalette
import hunoia.luno.records.habit.label
import hunoia.luno.records.habit.markTint
import hunoia.luno.records.habit.visual
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.BadgeVerticalPadding
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.HabitDayDotStroke
import hunoia.luno.ui.theme.HabitTodayDotGap
import hunoia.luno.ui.theme.HabitTodayDotMarkSize
import hunoia.luno.ui.theme.HabitTodayDotSize
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch

/** 打卡圆与勾的尺寸：命中区仍由外层 48dp 保证。 */
private val EntryCheckCircleSize = 30.dp
private val EntryCheckIconSize = 13.dp

/** 连击胶囊的水平内边距。 */
private val StreakBadgeHorizontalPadding = 7.dp

/** 步进胶囊：点按 = 加一个步长，长按 / 负号 = 修正。 */
private val StepPillHorizontalPadding = 8.dp

/**
 * 统一记录项执行面：记录中心「查看全部」的落点，也是统一列表内容。
 *
 * 行结构唯一（[EntryRow]）：色点 + 名称 / 状态副标题 / 近 7 天点阵 + 右侧操作区。
 * 四种记录方式只换「状态口径」与「操作区」，不各写一套行：
 * - `CHECK`（完成型）：打卡圆，点一下完成 / 再点撤销。
 * - `STEP`（数量型）：步进胶囊，显示当前 / 目标，点按加当前步长，长按换档位，负号做负向修正。
 * - `NUMBER`（数量型）：记一笔，打开数字键盘弹层。
 * - `NOTE`（文本型）：行内快速输入，点行看详情。
 *
 * 所有写入走 [EntryCenter]（事件是唯一写入形态，撤销 = 删最后一条事件）。
 */
@Composable
fun EntryListContent(
    onOpenEntry: (entryId: String) -> Unit,
    onNewEntry: () -> Unit,
    onRecordNumber: (entryId: String) -> Unit = {},
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
) {
    val config by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val today = rememberTodayEpochDay()
    val scope = rememberCoroutineScope()
    // 打卡（target=1）不需要确认：直接写回，靠振动反馈防误触；多次 / 步进 +1 走确认弹层。
    var pending by remember { mutableStateOf<PendingEntryCheck?>(null) }
    // 步进档位切换：列表卡片长按步进胶囊在档位间循环，写回记录项（entry.stepIndex）。
    var pendingStepSwitch by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val view = LocalView.current
    // 分组是纯函数（[groupEntriesToday]）：只在配置 / 日期变化时重算，重组不重建临时列表。
    val groups = remember(config, today) { groupEntriesToday(config, today) }
    val hasEntries = config.entries.isNotEmpty()
    val onNegativeStep: (EntryToday) -> Unit = { row ->
        val entry = row.entry
        if (entry.allowNegative) {
            scope.launch { EntryCenter.record(row.entryId, delta = -entry.primaryStep) }
        }
    }
    fun writeCheck(row: EntryToday) {
        scope.launch { EntryCenter.record(row.entryId) }
    }
    fun clearToday(row: EntryToday) {
        scope.launch { EntryCenter.clearDay(row.entryId, today) }
    }

    LunoPageList(
        modifier = modifier.fillMaxSize(),
        state = state,
    ) {
        lazy {
            if (!hasEntries) {
                item {
                    EmptyState(
                        message = stringResource(R.string.entry_empty),
                        action = {
                            PressTextButton(onClick = onNewEntry) {
                                Text(stringResource(R.string.entry_add))
                            }
                        },
                    )
                }
            } else {
                entryGroupItem(
                    R.string.entry_group_today_due,
                    groups.due,
                    config,
                    today,
                    onOpenEntry = onOpenEntry,
                    onCheck = { row ->
                        when {
                            row.form == EntryForm.NOTE -> Unit

                            row.form == EntryForm.COUNT && row.entry.inputMode == EntryInputMode.Direct ->
                                onRecordNumber(row.entryId)

                            // 步进：胶囊已写明步长（+10 3/8），点按直接加一步，不再拦确认。
                            row.entry.inputMode == EntryInputMode.Step -> {
                                view.hapticTick()
                                writeCheck(row)
                            }

                            // 打卡已完成 = 撤销今天（破坏性，走确认）。
                            row.checkedToday -> pending = row.toPendingCheck()

                            else -> {
                                view.hapticTick()
                                writeCheck(row)
                            }
                        }
                    },
                    onNegativeStep = { onNegativeStep(it) },
                    onCycleStep = { row ->
                        pendingStepSwitch = row.entryId to ((row.stepIndex + 1) % row.entry.safeSteps.size)
                    },
                )
                entryGroupItem(
                    R.string.entry_group_today_done,
                    groups.done,
                    config,
                    today,
                    onOpenEntry = onOpenEntry,
                    onCheck = { row ->
                        when {
                            row.form == EntryForm.NOTE -> Unit

                            row.form == EntryForm.COUNT && row.entry.inputMode == EntryInputMode.Direct ->
                                onRecordNumber(row.entryId)

                            row.entry.inputMode == EntryInputMode.Step -> {
                                view.hapticTick()
                                writeCheck(row)
                            }

                            else -> pending = row.toPendingCheck()
                        }
                    },
                    onNegativeStep = { onNegativeStep(it) },
                )
                entryGroupItem(
                    R.string.entry_group_today_logged,
                    groups.logged,
                    config,
                    today,
                    onOpenEntry = onOpenEntry,
                    onCheck = { row ->
                        when {
                            row.form == EntryForm.NOTE -> Unit

                            row.form == EntryForm.COUNT && row.entry.inputMode == EntryInputMode.Direct ->
                                onRecordNumber(row.entryId)

                            row.entry.inputMode == EntryInputMode.Step -> {
                                view.hapticTick()
                                writeCheck(row)
                            }

                            else -> pending = row.toPendingCheck()
                        }
                    },
                    onNegativeStep = { onNegativeStep(it) },
                )
                entryGroupItem(
                    R.string.entry_group_today_skipped,
                    groups.skipped,
                    config,
                    today,
                    onOpenEntry = onOpenEntry,
                    onCheck = { row ->
                        when {
                            row.form == EntryForm.NOTE -> Unit

                            row.form == EntryForm.COUNT && row.entry.inputMode == EntryInputMode.Direct ->
                                onRecordNumber(row.entryId)

                            row.entry.inputMode == EntryInputMode.Step -> {
                                view.hapticTick()
                                writeCheck(row)
                            }

                            else -> pending = row.toPendingCheck()
                        }
                    },
                    onNegativeStep = { onNegativeStep(it) },
                )
                archivedGroupItem(groups.archived, onOpenEntry = onOpenEntry)
            }
        }
    }

    pendingStepSwitch?.let { (entryId, nextIndex) ->
        androidx.compose.runtime.LaunchedEffect(entryId, nextIndex) {
            val entry = EntryCenter.entryById(entryId)
            if (entry != null) {
                EntryCenter.upsertEntry(entry.copy(stepIndex = nextIndex))
            }
            pendingStepSwitch = null
        }
    }

    pending?.let { action ->
        ConfirmDialog(
            title = stringResource(
                if (action.checked) {
                    R.string.entry_today_check_confirm_title
                } else {
                    R.string.entry_today_uncheck_confirm_title
                },
            ),
            text = stringResource(
                if (action.checked) {
                    R.string.entry_today_check_confirm_text
                } else {
                    R.string.entry_today_uncheck_confirm_text
                },
                action.name,
                action.nextCount,
                action.target,
            ),
            confirmLabel = stringResource(
                if (action.checked) {
                    R.string.entry_today_check_confirm_action
                } else {
                    R.string.entry_today_uncheck_confirm_action
                },
            ),
            // 撤销今天的打卡是破坏性（清除进度，连续天数可能变化）。
            destructive = !action.checked,
            onDismissRequest = { pending = null },
            onConfirm = {
                val row = groups.due.firstOrNull { it.entryId == action.entryId }
                    ?: groups.done.firstOrNull { it.entryId == action.entryId }
                    ?: groups.logged.firstOrNull { it.entryId == action.entryId }
                    ?: groups.skipped.firstOrNull { it.entryId == action.entryId }
                if (row != null) {
                    if (action.checked) writeCheck(row) else clearToday(row)
                }
                pending = null
            },
        )
    }
}

/** 已归档记录项分组：只读展示（点行进详情查看历史 / 在编辑页取消归档），不提供记录动作。 */
private fun androidx.compose.foundation.lazy.LazyListScope.archivedGroupItem(
    rows: List<EntryToday>,
    onOpenEntry: (String) -> Unit,
) {
    if (rows.isEmpty()) return
    item {
        group(title = stringResource(R.string.entry_group_archived)) {
            rows.forEach { row ->
                item { shape ->
                    EntryRow(
                        row = row,
                        subtitle = stringResource(R.string.entry_status_archived),
                        shape = shape,
                        onOpen = { onOpenEntry(row.entryId) },
                    )
                }
            }
        }
    }
}

/**
 * 行状态文案：只做「状态 → 文字」的映射，判定在 [EntryToday.rowStatus]。
 *
 * 记数（`NUMBER`）显示记到的值而不是次数——记数是测量值，不是次数。
 */
@Composable
internal fun entryStatusText(row: EntryToday): String = when {
    row.userSkipped -> stringResource(R.string.entry_status_user_skipped)

    else -> when (val status = row.rowStatus) {
        EntryRowStatus.NotRecorded -> if (row.form == EntryForm.NOTE) {
            stringResource(R.string.entry_status_note_empty)
        } else {
            stringResource(R.string.entry_status_not_recorded)
        }

        is EntryRowStatus.Progress -> stringResource(
            R.string.entry_status_progress,
            row.entry.formatValue(status.current),
            row.entry.formatValue(status.target),
        )

        is EntryRowStatus.OverLimit -> stringResource(
            R.string.entry_status_over_limit,
            row.entry.formatValue(status.current),
            row.entry.formatValue(status.target),
        )

        EntryRowStatus.Done -> stringResource(R.string.entry_status_done)

        EntryRowStatus.Skipped -> stringResource(R.string.entry_status_skipped)

        EntryRowStatus.Overdue -> stringResource(R.string.entry_status_overdue)

        is EntryRowStatus.Recorded -> if (row.form == EntryForm.COUNT) {
            // 计数项：显示今天记到的值（步进取当日合计，直接录入取当天末值）。
            stringResource(R.string.entry_status_today_value, row.entry.formatValue(row.todayValue))
        } else {
            stringResource(R.string.entry_today_count, status.count)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.entryGroupItem(
    titleRes: Int,
    rows: List<EntryToday>,
    config: EntryConfig,
    today: Long,
    onOpenEntry: (String) -> Unit,
    onCheck: (EntryToday) -> Unit,
    onNegativeStep: (EntryToday) -> Unit,
    onCycleStep: (EntryToday) -> Unit = {},
) {
    if (rows.isEmpty()) return
    item {
        group(title = stringResource(titleRes)) {
            rows.forEach { row ->
                item { shape ->
                    when {
                        row.form == EntryForm.NOTE -> EntryNoteRow(
                            row = row,
                            todayEvents = config.eventsOfDay(row.entryId, today).sortedByDescending { it.ts },
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            showQuickInput = true,
                        )

                        row.form == EntryForm.COUNT && row.entry.inputMode == EntryInputMode.Step -> EntryRow(
                            row = row,
                            subtitle = entryStatusText(row),
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            trailing = {
                                EntryStepCapsule(
                                    row = row,
                                    onClick = { onCheck(row) },
                                    onNegative = { onNegativeStep(row) },
                                    onCycleStep = { onCycleStep(row) },
                                )
                            },
                        )

                        row.form == EntryForm.COUNT -> EntryRow(
                            row = row,
                            subtitle = entryStatusText(row),
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(MinInteractiveSize)
                                        .clip(CircleShape)
                                        .pressClickable(onClick = { onCheck(row) }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = LunoIcons.Add.vector,
                                        contentDescription = stringResource(R.string.entry_record_number),
                                        tint = row.entry.colorSpec.toColor(),
                                    )
                                }
                            },
                        )

                        else -> EntryRow(
                            row = row,
                            subtitle = entryStatusText(row),
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            trailing = {
                                if (row.isCalendar && (row.state != HabitDayState.SKIPPED || row.userSkipped)) {
                                    EntryCheckButton(
                                        row = row,
                                        onClick = { onCheck(row) },
                                        accent = row.entry.colorSpec.toColor(),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 统一记录项行（完成型 / 数量型 / 文本型共用）：色点 + 名称 / 状态副标题 / 近 7 天点阵 + 右侧操作区。
 *
 * 行点按 = 详情页；右侧操作区按记录方式给：打卡圆 / 步进胶囊 / 记一笔。
 */
@Composable
internal fun EntryRow(
    row: EntryToday,
    subtitle: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    extra: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    LunoGroupItem(
        shape = shape,
        // 分割线左起点越过色点，对齐文字列（16 边距 + 色点 16 + 间距 12）。
        dividerStartInset = PageGutter + MarkColorSize + RowLeadingGap,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MinInteractiveSize)
                .pressClickable(onClick = onOpen)
                .padding(horizontal = PageGutter, vertical = RowTrailingGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val markColor = row.entry.colorSpec.toColor()
            Box(
                modifier =
                Modifier
                    .size(MarkColorSize)
                    .clip(SmallShape)
                    .background(markColor.copy(alpha = if (row.settledToday) 0.10f else 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(MarkColorSize / 2)
                        .clip(CircleShape)
                        .background(markColor.copy(alpha = if (row.settledToday) 0.7f else 1f)),
                )
            }
            Spacer(Modifier.width(RowLeadingGap))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        color =
                        if (row.settledToday) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (row.streak > 0) {
                        Spacer(Modifier.width(CardInnerSpacing))
                        StreakBadge(streak = row.streak, weekly = row.streakInWeeks)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.dots.isNotEmpty()) {
                    Spacer(Modifier.heightIn(min = CardInnerSpacing))
                    EntryTodayDots(
                        dots = row.dots,
                        primary = markColor,
                    )
                }
                extra?.invoke()
            }
            Spacer(Modifier.width(CardInnerSpacing))
            trailing?.invoke()
        }
    }
}

/** 连续打卡天数小胶囊（弱化、主色）。 */
@Composable
internal fun StreakBadge(streak: Long, modifier: Modifier = Modifier, weekly: Boolean = false) {
    Box(
        modifier =
        modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .padding(horizontal = StreakBadgeHorizontalPadding, vertical = BadgeVerticalPadding),
    ) {
        Text(
            text = stringResource(
                if (weekly) R.string.habit_streak_badge_weeks else R.string.habit_streak_badge,
                streak,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/** 近期打卡点阵：纯展示、不可点；格数按行宽自适应（不固定 7 天），最多 [EntryTodayDotMaxCount]。 */
@Composable
internal fun EntryTodayDots(
    dots: List<HabitDot>,
    primary: Color,
) {
    if (dots.isEmpty()) return
    val palette: HabitDayPalette = habitDayPalette(primary = primary, neutral = MaterialTheme.colorScheme.onSurfaceVariant)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val minCount = minOf(EntryTodayDotCount, dots.size)
        val perDot = (HabitTodayDotSize + HabitTodayDotGap).value
        val fit =
            (((maxWidth.value - HabitTodayDotSize.value) / perDot).toInt() + 1)
                .coerceIn(minCount, dots.size)
        Row(
            horizontalArrangement = Arrangement.spacedBy(HabitTodayDotGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            dots.takeLast(fit).forEach { dot ->
                val visual = dot.state.visual()
                Box(
                    modifier =
                    Modifier
                        .size(HabitTodayDotSize)
                        .clip(CircleShape)
                        .background(visual.fillColor(palette))
                        .border(HabitDayDotStroke, visual.borderColor(palette), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    HabitDayMarkIcon(
                        mark = visual.mark,
                        color = visual.markTint(palette),
                        modifier = Modifier.size(HabitTodayDotMarkSize),
                    )
                    // 多次习惯的部分完成：进度弧语义与日历格 / 面板点阵同源（HabitDot.progress）。
                    if (dot.isPartial) {
                        HabitProgressArc(
                            progress = dot.progress,
                            color = primary,
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = HabitDayDotStroke,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 打卡按钮：48dp 命中区。已达标 = 实心勾（再点 = 撤销今天）；
 * 未达标 = 空心描边（进行中画进度弧）。[accent] 默认主色，可传记录项色。
 */
@Composable
internal fun EntryCheckButton(
    row: EntryToday,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    // 比早先的 24dp 放大一圈，勾更醒目；命中区仍是 48dp。
    val circle = EntryCheckCircleSize
    val checkIcon = EntryCheckIconSize
    val clickLabel = stringResource(
        if (row.checkedToday) {
            R.string.entry_today_uncheck_confirm_title
        } else {
            R.string.entry_today_check_confirm_title
        },
    )
    val checked by animateFloatAsState(
        targetValue = if (row.checkedToday) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "entryCheck",
    )
    // 记录项色可能是任意自定义色：按亮度选黑 / 白勾，比固定 onPrimary 稳。
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    Box(
        modifier = modifier
            .size(MinInteractiveSize)
            .clip(CircleShape)
            .pressClickable(
                // 已达标也能点（撤销今天）；跳过日不画按钮（见调用处）。
                enabled = row.state != HabitDayState.SKIPPED,
                onClickLabel = clickLabel,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
            Modifier
                .size(circle)
                .graphicsLayer {
                    val s = 0.82f + 0.18f * checked
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center,
        ) {
            if (row.checkedToday) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LunoIcons.Check.vector,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(checkIcon),
                    )
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(hunoia.luno.ui.theme.cardSurfaceColor())
                        .border(CanvasStrokeWidth, accent.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (row.isPartial) {
                        HabitProgressArc(
                            progress = row.progress,
                            color = accent,
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = CanvasStrokeWidth,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 步进按钮（`STEP` 用）：显示当前 / 目标；点按加当前步长，长按在步进档位间循环切换
 * （1 / 10 / 100 / 自定义由记录项配置决定），负向修正入口由调用方给。
 */
@Composable
internal fun EntryStepCapsule(
    row: EntryToday,
    onClick: () -> Unit,
    onNegative: () -> Unit,
    modifier: Modifier = Modifier,
    onCycleStep: () -> Unit = {},
) {
    val accent = row.entry.colorSpec.toColor()
    val label = if (row.target > 0) {
        row.entry.progressText(row.todayValue, row.checkedToday) ?: row.entry.formatValue(row.todayValue)
    } else {
        row.entry.formatValue(row.todayValue)
    }
    val steps = row.entry.safeSteps
    val step = steps.getOrElse(row.stepIndex) { steps.first() }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.entry.allowNegative && row.count > 0) {
            Box(
                modifier = Modifier
                    .size(MinInteractiveSize)
                    .clip(CircleShape)
                    .pressClickable(onClick = onNegative),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(
            modifier = Modifier
                .heightIn(min = MinInteractiveSize)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.12f))
                .pressCombinedClickable(onClick = onClick, onLongClick = onCycleStep)
                .padding(horizontal = StepPillHorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+${row.entry.formatStep(step.step)}  $label",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                maxLines = 1,
            )
        }
    }
}

/**
 * 随记行：统一行外壳 + 今天的随记预览 + 一行快速输入。
 *
 * 轻量时间轴：一行输入写入事件即卡片；点行进详情看全文 / 展开为笔记。
 */
@Composable
internal fun EntryNoteRow(
    row: EntryToday,
    todayEvents: List<EntryEvent>,
    shape: Shape,
    onOpen: () -> Unit,
    showQuickInput: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        EntryRow(
            row = row,
            subtitle = entryStatusText(row),
            shape = shape,
            onOpen = onOpen,
            extra = {
                if (todayEvents.isNotEmpty()) {
                    Spacer(Modifier.heightIn(min = CardInnerSpacing))
                    todayEvents.takeLast(3).reversed().forEach { ev ->
                        Text(
                            text = ev.text.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (todayEvents.size > 3) {
                        Text(
                            text = stringResource(R.string.entry_today_more, todayEvents.size - 3),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
    }
    if (showQuickInput) {
        NoteQuickInputHost(
            row = row,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter, vertical = RowTrailingGap),
        )
    }
}

/** 随记快速输入宿主：持有草稿 / 选中标签状态，写入事件后清空。 */
@Composable
private fun NoteQuickInputHost(
    row: EntryToday,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val today = rememberTodayEpochDay()
    var draft by remember(row.entryId) { mutableStateOf("") }
    var selectedTags by remember(row.entryId) { mutableStateOf(setOf<String>()) }
    NoteQuickInput(
        entry = row.entry,
        draft = draft,
        onDraft = { draft = it },
        selectedTags = selectedTags,
        onToggleTag = { tag ->
            selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
        },
        onSave = {
            val text = draft.trim()
            if (text.isNotEmpty()) {
                scope.launch {
                    EntryCenter.addEvent(
                        EntryEvent.of(
                            entryId = row.entryId,
                            ts = System.currentTimeMillis(),
                            text = text.take(hunoia.luno.config.model.records.EntryMaxTextLength),
                            tags = selectedTags.toList(),
                            day = today,
                        ),
                    )
                }
                draft = ""
                selectedTags = emptySet()
            }
        },
        modifier = modifier,
    )
}

/**
 * 随记列表内的一行快速输入：输入 + 回车 / 保存写成事件；有标签时点选（可多选）。
 * 空内容不落库。轻量：不做富文本、不新造编辑器；展开为笔记走详情页。
 */
@Composable
private fun NoteQuickInput(
    entry: Entry,
    draft: String,
    onDraft: (String) -> Unit,
    selectedTags: Set<String>,
    onToggleTag: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = entry.colorSpec.toColor()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = CardInnerSpacing),
        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LunoCardInput(
                value = draft,
                onValueChange = onDraft,
                modifier = Modifier.weight(1f),
                placeholder = stringResource(R.string.entry_note_add),
                singleLine = true,
            )
            Spacer(Modifier.width(CardInnerSpacing))
            Box(
                modifier = Modifier
                    .size(MinInteractiveSize)
                    .clip(CircleShape)
                    .pressClickable(
                        enabled = draft.isNotBlank(),
                        onClick = onSave,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LunoIcons.Check.vector,
                    contentDescription = stringResource(R.string.entry_note_add),
                    tint = if (draft.isNotBlank()) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
            }
        }
        if (entry.tags.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                entry.tags.forEach { tag ->
                    val selected = tag in selectedTags
                    Box(
                        modifier = Modifier
                            .heightIn(min = SubMinInteractiveSize)
                            .clip(hunoia.luno.ui.theme.CapsuleShape)
                            .background(if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            .pressClickable(onClick = { onToggleTag(tag) })
                            .padding(horizontal = RowLeadingGap),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
