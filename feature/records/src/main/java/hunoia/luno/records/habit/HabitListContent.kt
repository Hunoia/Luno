package hunoia.luno.records.habit

import android.view.View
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
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.HabitDot
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.HabitCenter
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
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
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch

/** 方形卡名称与打卡圆之间的呼吸位；比行内间距大一点。 */
private val HabitTileNameGap = 10.dp

/** 打卡圆与勾的尺寸：命中区仍由外层 48dp 保证。 */
private val HabitCheckCircleSize = 30.dp
private val HabitCheckIconSize = 13.dp

/** 连击胶囊的水平内边距。 */
private val StreakBadgeHorizontalPadding = 7.dp

/**
 * 习惯执行面：主页「习惯」tab 嵌入用。
 *
 * 共享主页外壳的顶栏，没有自己的顶栏 / 返回键 / FAB；
 * 新建入口是底栏的功能球，空态里的按钮走同一个入口（[onNewHabit]）。
 * 数据源 [HabitCenter.habitConfig]；打卡 / 撤销走 domain 门面（配置写入，不走 Action）。
 *
 * 这里只做**今天**的状态展示与打卡；行点按 = [HabitDetailScreen]（历史补卡 / 热力图，
 * 编辑入口在详情页顶栏）。三段分组：今日待打卡 / 今日已完成 / 今日无需打卡（跳过）；
 * 组内保持配置顺序。打卡反馈：单次习惯直接写回 + 振动；多次习惯 +1 与撤销（破坏性）走确认弹层。
 */
@Composable
fun HabitListContent(
    onOpenHabit: (habitId: String) -> Unit,
    onNewHabit: () -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
) {
    val config by HabitCenter.habitConfig.collectAsStateWithLifecycle(initialValue = HabitCenter.latestHabitConfig())
    val today = rememberTodayEpochDay()
    val scope = rememberCoroutineScope()
    // 打卡（target=1）不需要确认：直接写回，靠振动反馈防误触；只有撤销（清 streak，破坏性）
    // 和多次习惯的 +1（一次点击多加一格进度）仍走确认弹层（ui-guidelines §3.2-5）。
    var pending by remember { mutableStateOf<PendingHabitCheck?>(null) }
    val view = LocalView.current
    // 分组是纯函数（[groupHabitsToday]）：只在配置 / 日期变化时重算，重组不重建临时列表。
    val groups = remember(config, today) { groupHabitsToday(config, today) }

    LunoPageList(
        modifier = modifier.fillMaxSize(),
        state = state,
    ) {
        lazy {
            if (config.habits.isEmpty()) {
                item {
                    EmptyState(
                        message = stringResource(R.string.habit_empty),
                        action = {
                            PressTextButton(onClick = onNewHabit) {
                                Text(stringResource(R.string.habit_add))
                            }
                        },
                    )
                }
            } else {
                habitGroupItem(R.string.habit_group_today_due, groups.due, onOpenHabit, view) {
                    if (it.checked && it.target == 1) {
                        // 单次习惯直接打卡：振动 + 状态行变化即反馈，不走弹层。
                        view.hapticTick()
                        scope.launch { HabitCenter.incrementHabit(it.habitId, today) }
                    } else {
                        pending = it
                    }
                }
                habitGroupItem(R.string.habit_group_today_done, groups.done, onOpenHabit, view) {
                    pending = it
                }
                habitGroupItem(R.string.habit_group_today_skipped, groups.skipped, onOpenHabit, view) {
                    pending = it
                }
            }
        }
    }

    pending?.let { action ->
        ConfirmDialog(
            title = stringResource(
                if (action.checked) {
                    R.string.habit_today_check_confirm_title
                } else {
                    R.string.habit_today_uncheck_confirm_title
                },
            ),
            text = stringResource(
                if (action.checked) {
                    R.string.habit_today_check_confirm_text
                } else {
                    R.string.habit_today_uncheck_confirm_text
                },
                action.name,
                action.nextCount,
                action.target,
            ),
            confirmLabel = stringResource(
                if (action.checked) {
                    R.string.habit_today_check_confirm_action
                } else {
                    R.string.habit_today_uncheck_confirm_action
                },
            ),
            // 撤销今天的打卡是破坏性（清除进度，连续天数可能变化）。
            destructive = !action.checked,
            onDismissRequest = { pending = null },
            onConfirm = {
                if (action.checked) {
                    scope.launch { HabitCenter.incrementHabit(action.habitId, today) }
                } else {
                    scope.launch { HabitCenter.setHabitCheck(action.habitId, today, false) }
                }
                pending = null
            },
        )
    }
}

/** 一次打卡 / 撤销的确认上下文：弹层文案从这里派生，写完由 [HabitListContent] 清空。 */
internal data class PendingHabitCheck(
    val habitId: String,
    val name: String,
    val checked: Boolean,
    /** 打卡后要达到的次数（展示用）；撤销时不使用。 */
    val nextCount: Int,
    val target: Int,
)

@Composable
internal fun habitStatusText(row: HabitToday): String = when {
    row.checkedToday -> if (row.target > 1) {
        stringResource(R.string.habit_status_progress, row.count, row.target)
    } else {
        stringResource(R.string.habit_status_done)
    }

    row.state == HabitDayState.SKIPPED -> stringResource(R.string.habit_status_skipped)

    row.state == HabitDayState.OVERDUE -> stringResource(R.string.habit_status_overdue)

    else -> stringResource(R.string.habit_status_due)
}

private fun androidx.compose.foundation.lazy.LazyListScope.habitGroupItem(
    titleRes: Int,
    rows: List<HabitToday>,
    onOpenHabit: (String) -> Unit,
    view: View,
    onCheck: (PendingHabitCheck) -> Unit,
) {
    if (rows.isEmpty()) return
    item {
        group(title = stringResource(titleRes)) {
            rows.forEach { row ->
                item { shape ->
                    HabitTodayRow(
                        row = row,
                        subtitle = habitStatusText(row),
                        shape = shape,
                        onOpen = { onOpenHabit(row.habitId) },
                        onCheck = { onCheck(row.toPendingCheck()) },
                    )
                }
            }
        }
    }
}

internal fun HabitToday.toPendingCheck(): PendingHabitCheck = PendingHabitCheck(
    habitId = habitId,
    name = name,
    checked = !checkedToday,
    nextCount = nextCount,
    target = target,
)

/**
 * 今日习惯行：色点 + 名称 / 状态副标题 / 近 7 天点阵 + 右侧打卡按钮。
 * 行点按 = 详情页；打卡按钮点按 = 确认弹层（每次 +1 / 撤销今天）。
 */
@Composable
internal fun HabitTodayRow(
    row: HabitToday,
    subtitle: String,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.small,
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
            val markColor = row.habit.colorSpec.toColor()
            Box(
                modifier =
                Modifier
                    .size(MarkColorSize)
                    .clip(SmallShape)
                    .background(markColor.copy(alpha = if (row.checkedToday) 0.10f else 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(MarkColorSize / 2)
                        .clip(CircleShape)
                        .background(markColor.copy(alpha = if (row.checkedToday) 0.7f else 1f)),
                )
            }
            Spacer(Modifier.width(RowLeadingGap))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleMedium,
                        color =
                        if (row.checkedToday) {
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
                Spacer(Modifier.heightIn(min = CardInnerSpacing))
                HabitTodayDots(
                    dots = row.dots,
                    primary = row.habit.colorSpec.toColor(),
                )
            }
            Spacer(Modifier.width(CardInnerSpacing))
            // 跳过日今天不用打卡：不画按钮（避免一个无效的空圈）。
            if (row.state != HabitDayState.SKIPPED) {
                HabitCheckButton(
                    row = row,
                    onClick = onCheck,
                    accent = markColor,
                )
            }
        }
    }
}

/**
 * 今日习惯的方形卡（记录中心用）：只留名称 + 色点 + 打卡圆。
 *
 * 状态文案、点阵、连击都在详情页看；多次习惯的进度由打卡圆内的弧表示。
 * 与 [HabitTodayRow] 共用 [HabitCheckButton] 与打卡 / 撤销口径。
 */
@Composable
internal fun HabitTodayTile(
    row: HabitToday,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val markColor = row.habit.colorSpec.toColor()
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
                    .background(markColor.copy(alpha = if (row.checkedToday) 0.10f else 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(MarkColorSize / 2)
                        .clip(CircleShape)
                        .background(markColor.copy(alpha = if (row.checkedToday) 0.7f else 1f)),
                )
            }
            Spacer(Modifier.width(HabitTileNameGap))
            Text(
                text = row.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (row.checkedToday) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 跳过日不画按钮（与今日行同口径：避免一个无效的空圈）。
            if (row.state != HabitDayState.SKIPPED) {
                Spacer(Modifier.width(TileInnerPadding))
                HabitCheckButton(row = row, onClick = onCheck, accent = markColor)
            }
        }
    }
}

/** 连续打卡天数小胶囊（弱化、主色）。 */
@Composable
private fun StreakBadge(streak: Long) {
    Box(
        modifier =
        Modifier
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

/** 近期打卡点阵：纯展示、不可点；格数按行宽自适应（不固定 7 天），最多 [HabitTodayDotMaxCount]。 */
@Composable
internal fun HabitTodayDots(
    dots: List<HabitDot>,
    primary: Color,
) {
    if (dots.isEmpty()) return
    val palette = habitDayPalette(primary = primary, neutral = MaterialTheme.colorScheme.onSurfaceVariant)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val minCount = minOf(HabitTodayDotCount, dots.size)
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
 * 未达标 = 空心描边（进行中画进度弧）。[accent] 默认主色，习惯页 / 记录中心可传习惯色。
 */
@Composable
internal fun HabitCheckButton(
    row: HabitToday,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    // 比早先的 24dp 放大一圈，勾更醒目；命中区仍是 48dp。
    val circle = HabitCheckCircleSize
    val checkIcon = HabitCheckIconSize
    val clickLabel = stringResource(
        if (row.checkedToday) {
            R.string.habit_today_uncheck_confirm_title
        } else {
            R.string.habit_today_check_confirm_title
        },
    )
    val checked by animateFloatAsState(
        targetValue = if (row.checkedToday) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "habitCheck",
    )
    // 习惯色可能是任意自定义色：按亮度选黑 / 白勾，比固定 onPrimary 稳。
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
                        .background(cardSurfaceColor())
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
