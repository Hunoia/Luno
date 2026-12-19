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
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.HabitDot
import hunoia.luno.config.model.records.formatStep
import hunoia.luno.config.model.records.formatValue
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
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch

/** 方形卡名称与打卡圆之间的呼吸位；比行内间距大一点。 */
private val EntryTileNameGap = 10.dp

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
 * 四类预设按 [EntryForm] 渲染卡片：
 * - `CHECK`：点按即完成 / 取消（沿用习惯卡片、点阵与连击）；
 * - `STEP`：进度 + 步进按钮（默认步长，长按 / 负号做负向修正，保留为事件）；
 * - `NUMBER`：最近值 + 「记一笔」打开数字键盘弹层；
 * - `NOTE`：时间轴卡片流，列表内一行输入快速随记，点卡片看详情。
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
            scope.launch {
                EntryCenter.addEvent(stepEvent(row.entryId, today, -entry.primaryStep, entry))
            }
        }
    }
    fun writeCheck(row: EntryToday) {
        if (row.entry.form == EntryForm.STEP) {
            val step = row.entry.safeSteps.getOrElse(row.stepIndex) { row.entry.safeSteps.first() }.step
            scope.launch { EntryCenter.addEvent(stepEvent(row.entryId, today, step, row.entry)) }
        } else {
            scope.launch { EntryCenter.addEvent(checkEvent(row.entryId, today)) }
        }
    }
    fun clearToday(row: EntryToday) {
        scope.launch {
            val live = EntryCenter.getConfig()
            live.eventsOfDay(row.entryId, today).forEach { ev ->
                if (ev.text == null) EntryCenter.removeEvent(ev.id)
            }
        }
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

                            row.form == EntryForm.NUMBER -> onRecordNumber(row.entryId)

                            row.form == EntryForm.STEP || row.checkedToday -> pending = row.toPendingCheck()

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
                            row.form == EntryForm.NUMBER -> onRecordNumber(row.entryId)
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
                            row.form == EntryForm.NUMBER -> onRecordNumber(row.entryId)
                            else -> pending = row.toPendingCheck()
                        }
                    },
                    onNegativeStep = { onNegativeStep(it) },
                )
            }
        }
    }

    pendingStepSwitch?.let { (entryId, nextIndex) ->
        androidx.compose.runtime.LaunchedEffect(entryId, nextIndex) {
            val entry = EntryCenter.getConfig().entryById(entryId)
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
                    ?: groups.skipped.firstOrNull { it.entryId == action.entryId }
                if (row != null) {
                    if (action.checked) writeCheck(row) else clearToday(row)
                }
                pending = null
            },
        )
    }
}

/** 一条打卡事件（值固定 1）。 */
internal fun checkEvent(entryId: String, day: Long, now: Long = System.currentTimeMillis()): EntryEvent = EntryEvent.of(entryId = entryId, ts = now, value = 1.0, day = day)

/** 一条步进事件（值 = ±步长；负向修正原样保留）。 */
internal fun stepEvent(entryId: String, day: Long, delta: Double, entry: Entry?, now: Long = System.currentTimeMillis()): EntryEvent = EntryEvent.of(entryId = entryId, ts = now, value = if (entry?.form == EntryForm.STEP) delta else 1.0, day = day)

@Composable
internal fun entryStatusText(row: EntryToday): String = when {
    row.form == EntryForm.NOTE -> if (row.recordedToday) {
        stringResource(R.string.entry_status_recorded)
    } else {
        stringResource(R.string.entry_status_note_empty)
    }

    row.form == EntryForm.NUMBER -> when {
        !row.isCalendar -> if (row.recordedToday) {
            stringResource(R.string.entry_status_today_value, row.entry.formatValue(row.todayValue))
        } else {
            stringResource(R.string.trend_not_recorded_today)
        }

        row.recordedToday -> stringResource(
            R.string.entry_status_progress,
            row.entry.formatValue(row.todayValue),
            row.entry.formatValue(row.entry.safeDailyTarget),
        )

        else -> stringResource(R.string.entry_status_due)
    }

    !row.isCalendar -> if (row.recordedToday) {
        stringResource(R.string.entry_status_today_value, row.entry.formatValue(row.todayValue))
    } else {
        stringResource(R.string.trend_not_recorded_today)
    }

    row.checkedToday -> row.entry.progressText(row.count, true) ?: stringResource(R.string.entry_status_done)

    row.state == HabitDayState.SKIPPED -> stringResource(R.string.entry_status_skipped)

    row.state == HabitDayState.OVERDUE -> stringResource(R.string.entry_status_overdue)

    row.entry.target == hunoia.luno.config.model.records.EntryTarget.TARGET -> stringResource(
        R.string.entry_status_progress,
        row.entry.formatValue(row.count.toDouble()),
        row.entry.formatValue(row.entry.safeDailyTarget),
    )

    else -> stringResource(R.string.entry_status_due)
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

                        row.form == EntryForm.STEP -> EntryTodayRow(
                            row = row,
                            subtitle = entryStatusText(row),
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            onCheck = { onCheck(row) },
                            trailing = {
                                EntryStepCapsule(
                                    row = row,
                                    onClick = { onCheck(row) },
                                    onNegative = { onNegativeStep(row) },
                                    onCycleStep = { onCycleStep(row) },
                                )
                            },
                        )

                        row.form == EntryForm.NUMBER -> EntryTodayRow(
                            row = row,
                            subtitle = entryStatusText(row),
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            onCheck = { onCheck(row) },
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

                        else -> EntryTodayRow(
                            row = row,
                            subtitle = entryStatusText(row),
                            shape = shape,
                            onOpen = { onOpenEntry(row.entryId) },
                            onCheck = { onCheck(row) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 记录项行（打卡 / 步进 / 记数共用）：色点 + 名称 / 状态副标题 / 近 7 天点阵 + 右侧操作按钮。
 * 行点按 = 详情页；右侧按钮：打卡 = 打卡圆，步进 = 步进胶囊（点击加、长按 / 负号修正），记数 = 记一笔。
 */
@Composable
internal fun EntryTodayRow(
    row: EntryToday,
    subtitle: String,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.small,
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
                        StreakBadge(streak = row.streak)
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
            }
            Spacer(Modifier.width(CardInnerSpacing))
            if (trailing != null) {
                trailing()
            } else if (row.isCalendar && row.state != HabitDayState.SKIPPED) {
                EntryCheckButton(
                    row = row,
                    onClick = onCheck,
                    accent = markColor,
                )
            }
        }
    }
}

/**
 * 今日记录项的方形卡（记录中心用）：只留名称 + 色点 + 操作按钮。
 *
 * 状态文案、点阵、连击都在详情页看；进度由按钮内的弧 / 胶囊表示。
 */
@Composable
internal fun EntryTodayTile(
    row: EntryToday,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val markColor = row.entry.colorSpec.toColor()
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MinInteractiveSize)
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
            Spacer(Modifier.width(EntryTileNameGap))
            Text(
                text = row.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (row.settledToday) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 跳过日不画按钮（与今日行同口径：避免一个无效的空圈）。
            if (row.isCalendar && row.state != HabitDayState.SKIPPED) {
                Spacer(Modifier.width(hunoia.luno.ui.theme.TileInnerPadding))
                EntryCheckButton(row = row, onClick = onCheck, accent = markColor)
            }
        }
    }
}

/** 连续打卡天数小胶囊（弱化、主色）。 */
@Composable
internal fun StreakBadge(streak: Long, modifier: Modifier = Modifier) {
    Box(
        modifier =
        modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .padding(horizontal = StreakBadgeHorizontalPadding, vertical = BadgeVerticalPadding),
    ) {
        Text(
            text = stringResource(R.string.habit_streak_badge, streak),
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
        row.entry.progressText(row.count, row.checkedToday) ?: row.entry.formatValue(row.count.toDouble())
    } else {
        row.entry.formatValue(row.count.toDouble())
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
 * 随记时间轴卡片：列表内展示今天的随记 + 一行快速输入。
 *
 * 轻量时间轴：一行输入写入事件即卡片；点卡片进详情看全文 / 展开为笔记。
 */
@Composable
internal fun EntryNoteRow(
    row: EntryToday,
    todayEvents: List<EntryEvent>,
    shape: androidx.compose.ui.graphics.Shape,
    onOpen: () -> Unit,
    showQuickInput: Boolean = false,
) {
    val events = todayEvents
    val markColor = row.entry.colorSpec.toColor()
    Column(modifier = Modifier.fillMaxWidth()) {
        LunoGroupItem(shape = shape) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PageGutter, vertical = RowTrailingGap),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressClickable(onClick = onOpen),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(MarkColorSize)
                            .clip(SmallShape)
                            .background(markColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(MarkColorSize / 2)
                                .clip(CircleShape)
                                .background(markColor),
                        )
                    }
                    Spacer(Modifier.width(RowLeadingGap))
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.entry_today_count, events.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (events.isNotEmpty()) {
                    Spacer(Modifier.heightIn(min = CardInnerSpacing))
                    events.takeLast(3).reversed().forEach { ev ->
                        Text(
                            text = ev.text.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (events.size > 3) {
                        Text(
                            text = stringResource(R.string.entry_today_more, events.size - 3),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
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
