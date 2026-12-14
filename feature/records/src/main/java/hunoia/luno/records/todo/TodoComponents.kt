package hunoia.luno.records.todo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.TodoPriority
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.LunoLinearProgress
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.ProgressBarHeight
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.trackSurfaceColor
import java.time.LocalDate
import java.time.ZoneId

/** 待办行的一次性几何。 */
private val TodoCheckRingStroke = 1.5.dp
private val TodoCheckIconSize = 14.dp
private val TodoMetaChipVPadding = 2.dp
private val TodoMetaIconSize = 14.dp

/*
 * 待办页的共享小件：勾选圆点、顶部进度摘要。
 * 视觉 token 取自 :ui:design 主题（squircle / 胶囊 / 语义色），页面不另开色板。
 */

/**
 * 完成切换圆点：48dp 命中区（视觉 24dp）。两种状态都是**空心描边**——
 * 未完成 = 中性描边；已完成 = 主色描边 + 主色勾号（勾号 spring 缩放淡入），不画实心圆。
 *
 * 无障碍按「动作 + 目标」发声（`标记完成：买牛奶`），并用 `toggleableState`
 * 报勾选态；不用确认弹层的标题文案当标签——现在点勾即时生效，没有确认层。
 */
@Composable
fun TodoCheckToggle(
    done: Boolean,
    text: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val actionLabel = stringResource(
        if (done) R.string.todo_check_uncomplete else R.string.todo_check_complete,
        text,
    )
    val checkProgress by animateFloatAsState(
        targetValue = if (done) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "todoCheckProgress",
    )
    val ringColor by animateColorAsState(
        targetValue = if (done) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.55f),
        animationSpec = tween(MotionSubtle),
        label = "todoCheckRing",
    )
    Box(
        modifier = modifier
            .size(MinInteractiveSize)
            .clip(CircleShape)
            .pressClickable(onClickLabel = actionLabel, role = Role.Checkbox, onClick = onToggle)
            .semantics { toggleableState = ToggleableState(done) },
        contentAlignment = Alignment.Center,
    ) {
        // 空心描边：完成时描边转主色，勾号叠在圈内，不填底色。
        Box(
            Modifier
                .size(RowIconSize)
                .clip(CircleShape)
                .border(TodoCheckRingStroke, ringColor, CircleShape),
        )
        Icon(
            imageVector = LunoIcons.Check.vector,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier
                .size(TodoCheckIconSize)
                .graphicsLayer {
                    scaleX = checkProgress
                    scaleY = checkProgress
                    alpha = checkProgress
                },
        )
    }
}

/**
 * 顶部进度摘要（无卡片）：一行「N 项待完成」+ 右侧过期 / 已完成计数，下方 3dp 进度线。
 *
 * 取代原来的进度卡：待办页是执行面，首屏空间优先给列表；进度线一条即可扫读。
 * [overdue] > 0 时右侧改为过期的 error 计数（比「已完成」更该被看见）。
 */
@Composable
fun TodoProgressHeader(
    pending: Int,
    done: Int,
    overdue: Int,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val total = pending + done
    val target = if (total == 0) 0f else done.toFloat() / total
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(MotionSubtle),
        label = "todoProgress",
    )
    val trailing = when {
        overdue > 0 -> pluralStringResource(R.plurals.todo_progress_overdue, overdue, overdue)
        done > 0 -> pluralStringResource(R.plurals.todo_progress_done, done, done)
        else -> null
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (pending == 0) {
                    stringResource(R.string.todo_progress_all_done)
                } else {
                    stringResource(R.string.todo_progress_remaining, pending)
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailing?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overdue > 0) scheme.error else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            trailingContent?.let { content ->
                Spacer(Modifier.width(RowTrailingGap))
                content()
            }
        }
        Spacer(Modifier.height(RowTrailingGap))
        // 进度线：波浪确定进度（M3 1.5 expressive），轨道常驻；组件自带 0 进度态。
        LunoLinearProgress(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(ProgressBarHeight),
        )
    }
}

/**
 * 重要性轴：低 / 高 两枚胶囊，直接内联在卡片里（不叠第二层弹层）。
 *
 * 「重要」= 高（默认），低 = 不重要；这里省掉说明文字，标签本身就是口径。
 */
@Composable
internal fun TodoPriorityRow(
    priority: TodoPriority,
    onSelect: (TodoPriority) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinInteractiveSize),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = stringResource(R.string.todo_priority),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TodoPriority.entries.forEach { option ->
            val selected = option == priority
            PressTextButton(
                onClick = { onSelect(option) },
                colors = ButtonDefaults.textButtonColors(
                    containerColor = if (selected) scheme.primary else cardSurfaceColor(),
                    contentColor = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                ),
                contentPadding = PaddingValues(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            ) {
                Text(text = priorityLabel(option), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun priorityLabel(priority: TodoPriority): String = stringResource(
    when (priority) {
        TodoPriority.Low -> R.string.todo_priority_low
        TodoPriority.High -> R.string.todo_priority_high
    },
)

/**
 * 截止日入口：与提醒分开——「什么时候算逾期」不等于「什么时候弹通知」。
 *
 * 不限制选过去：补录一项昨天到期的任务也是合法输入。
 */
@Composable
internal fun DueEntryRow(
    dueDay: Long?,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinInteractiveSize),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = MinInteractiveSize)
                .pressClickable(
                    onClickLabel = stringResource(R.string.todo_due_date),
                    onClick = onPick,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(RowIconBadgeSize),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LunoIcons.DateRange.vector,
                    contentDescription = null,
                    modifier = Modifier.size(CompactControlIconSize),
                    tint = if (dueDay != null) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(CardInnerSpacing))
            Text(
                text = dueLabel(dueDay),
                style = MaterialTheme.typography.bodyMedium,
                color = if (dueDay != null) scheme.onSurface else scheme.onSurfaceVariant,
            )
        }
        if (dueDay != null) {
            PressIconButton(onClick = onClear) {
                Icon(
                    imageVector = LunoIcons.Close.vector,
                    contentDescription = stringResource(R.string.todo_due_date_clear),
                    modifier = Modifier.size(CompactControlIconSize),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun dueLabel(dueDay: Long?, today: Long = LocalDate.now().toEpochDay()): String {
    if (dueDay == null) return stringResource(R.string.todo_due_date_unset)
    return when (dueDay - today) {
        0L -> stringResource(R.string.todo_reminder_day_today)

        1L -> stringResource(R.string.todo_reminder_day_tomorrow)

        else -> {
            val date = LocalDate.ofEpochDay(dueDay)
            stringResource(R.string.todo_reminder_day_date, date.monthValue, date.dayOfMonth)
        }
    }
}

/**
 * 卡片元信息行：截止日 + 优先级 + 提醒，合成一条可换行的 FlowRow，只在有值时显示。
 *
 * 重要性轴是二元：默认高（重要）不占位，只有低优先级显示弱化标签，避免每张卡都多一块色。
 * 提醒和截止日同排（宽屏一行排下、窄屏自动换行），不再另叠一行，卡片更矮。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodoMetaLine(
    dueDay: Long?,
    priority: TodoPriority,
    reminder: TodoReminder?,
    nowMillis: Long,
    today: Long,
) {
    val showPriority = priority == TodoPriority.Low
    if (dueDay == null && !showPriority && reminder == null) return
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
    ) {
        dueDay?.let { day ->
            val overdue = day < today
            val dueToday = day == today
            TodoMetaChip(
                text = dueLabel(day, today),
                container = when {
                    overdue -> scheme.errorContainer
                    dueToday -> scheme.primaryContainer
                    else -> trackSurfaceColor()
                },
                content = when {
                    overdue -> scheme.onErrorContainer
                    dueToday -> scheme.onPrimaryContainer
                    else -> scheme.onSurfaceVariant
                },
            )
        }
        if (showPriority) {
            TodoMetaChip(
                text = priorityLabel(priority),
                container = trackSurfaceColor(),
                content = scheme.onSurfaceVariant,
            )
        }
        reminder?.let { item -> TodoMetaReminder(reminder = item, nowMillis = nowMillis) }
    }
}

/**
 * 行内提醒（与截止日同排）：闹钟 + 文案，按紧迫度着色。过期补「已过期 ·」，
 * 与通知正文共用同一套格式，列表和通知不会对不上。
 */
@Composable
private fun TodoMetaReminder(
    reminder: TodoReminder,
    nowMillis: Long,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val label = TodoReminderFormat.label(context, reminder, nowMillis)
    val tone = reminder.tone(nowMillis, ZoneId.systemDefault())
    val color = when (tone) {
        ReminderTone.Overdue -> scheme.error
        ReminderTone.Soon -> scheme.primary
        ReminderTone.Neutral -> scheme.onSurfaceVariant
    }
    val text = if (tone == ReminderTone.Overdue) {
        stringResource(R.string.todo_reminder_overdue_body, label)
    } else {
        label
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = LunoIcons.Alarm.vector,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(TodoMetaIconSize),
        )
        Spacer(Modifier.width(TileInnerPadding))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 非交互文字胶囊：元信息用，宽度随内容。 */
@Composable
private fun TodoMetaChip(text: String, container: Color, content: Color) {
    Surface(shape = CapsuleShape, color = container) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = CardInnerSpacing, vertical = TodoMetaChipVPadding),
            maxLines = 1,
        )
    }
}
