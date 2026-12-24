package hunoia.luno.gridpanel.internal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.gridpanel.LocalGridPanelClose
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.geometry.ItemCorner
import hunoia.luno.gridpanel.ui.gridPanelOnCardColor
import hunoia.luno.records.TodoExtras
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.todo.ReminderTone
import hunoia.luno.records.todo.TodoReminderFormat
import hunoia.luno.records.todo.TodoUnit
import hunoia.luno.records.todo.TodoWidgetRow
import hunoia.luno.records.todo.rememberNow
import hunoia.luno.records.todo.todoWidgetProjection
import hunoia.luno.records.todo.tone
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.containerShape
import kotlinx.coroutines.launch

/**
 * 代办部件：待办列表（仅未完成，可滚动）。
 *
 * 数据源 [TodoCenter.todoConfig]（JSON DataStore，MultiProcess），经 domain 门面订阅。
 * 完成写回走 [TodoCenter.toggleTodo]——应用内状态变更，不走 Dispatcher（architecture §1.3）。
 * 完成即从部件消失（管理页仍可见、可撤销）；「+」/点条目直达待办编辑弹窗 Activity
 * （[TodoExtras.ACTIVITY_TODO_EDIT]，与桌面部件同一入口，行为一致）。
 */

/** 行高：固定高度，列表用 verticalScroll 滚动（不再截断 +M）。 */
private val TodoRowH = 32.dp

/** 组头行高：比待办行矮，只放组名 + 进度。 */
private val TodoGroupHeaderH = 20.dp

/**
 * 行内「图标 + 时间」需要的最小内容宽：低于它只保留闹钟图标、隐藏时间文案。
 * 时间文案是无 weight 的固有宽度，宽不够时会先把正文挤成 0（窄宽部件必现）。
 */
private val TodoReminderLabelMinWidth = 160.dp

@Composable
internal fun TodoListCell(
    modifier: Modifier = Modifier,
    spanX: Int = 2,
    spanY: Int = 2,
    enabled: Boolean = true,
    params: String? = null,
) {
    val config by TodoCenter.todoConfig.collectAsState(initial = TodoCenter.latestTodoConfig())
    val onCard = gridPanelOnCardColor
    val accent = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val closePanel = LocalGridPanelClose.current

    // 只展示未完成：完成即从部件消失（管理页仍可见、可撤销）。
    // 与待办页同一份卡投影：组卡出组头 + 子项，标题按卡数计数（一组 N 条算一张卡）。
    val now = rememberNow()
    val projection = remember(config.todos, now) { todoWidgetProjection(config.todos, now) }

    // 新建 / 编辑都直达待办编辑弹窗 Activity（与桌面部件同一入口、同一 Intent 构造）。
    fun openTodoDialog(todoId: String? = null) {
        context.startActivity(TodoExtras.editIntent(context, todoId))
        closePanel()
    }

    // 标题点击：只进 Luno 待办列表页，不自动开弹窗。
    fun openTodoList() {
        context.startActivity(TodoExtras.openListIntent(context))
        closePanel()
    }

    // 双击确认：单点起圆环倒计时，倒计时内再点标记完成；超时取消。同一时刻只一条倒计时。
    var pendingId by remember { mutableStateOf<String?>(null) }
    val progress = rememberConfirmProgress(
        key = pendingId,
        onTimeout = { pendingId = null },
    )
    // 进入编辑态（enabled=false）时取消未完成的确认。
    LaunchedEffect(enabled) {
        if (!enabled) pendingId = null
    }

    val cellDesc = pluralStringResource(R.plurals.grid_panel_todo_desc, projection.unitCount, projection.unitCount)
    val addDesc = stringResource(R.string.grid_panel_todo_add)
    val openListDesc = stringResource(R.string.grid_panel_todo_open_list)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(containerShape(ItemCorner))
            .semantics { contentDescription = cellDesc },
    ) {
        val contentW = (maxWidth - WidgetInnerPadding * 2).coerceAtLeast(24.dp)
        // 窄宽时行内隐藏提醒时间文案，把宽度让回正文，避免正文被时间全挡住。
        val showReminderLabel = contentW >= TodoReminderLabelMinWidth

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(WidgetInnerPadding),
        ) {
            // 标题行：主色点 + 「待办 · N」（N = 未完成数）+ 右侧「+」添加按钮。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.grid_panel_todo_title, projection.unitCount),
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (enabled) {
                                Modifier
                                    .clickable { openTodoList() }
                                    .semantics { contentDescription = openListDesc }
                            } else {
                                Modifier
                            },
                        ),
                    style = MaterialTheme.typography.titleSmall,
                    color = onCard,
                    fontSize = (contentW.value * 0.11f).coerceIn(10f, 14f).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (enabled) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .pressClickable(onClick = { openTodoDialog() })
                            .semantics { contentDescription = addDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LunoIcons.Add.vector,
                            contentDescription = null,
                            tint = onCard.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (projection.rows.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.grid_panel_todo_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = onCard.copy(alpha = 0.5f),
                    )
                }
            } else {
                // 滚动只在运行态启用：编辑态滚动让给层根拖拽（镜像 clipboard userScrollEnabled）。
                val scrollState = rememberScrollState()
                val flingGate = remember(scrollState) {
                    PanelFlingGate { scrollState.maxValue > 0 }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(flingGate)
                        .then(if (enabled) Modifier.verticalScroll(scrollState) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    projection.rows.forEach { row ->
                        when (row) {
                            is TodoWidgetRow.GroupHeader -> TodoGroupHeaderRow(
                                unit = row.unit,
                                onCard = onCard,
                                enabled = enabled,
                                onOpen = { openTodoList() },
                            )

                            is TodoWidgetRow.Item -> {
                                val todo = row.todo
                                TodoRow(
                                    todo = todo,
                                    now = now,
                                    pending = pendingId == todo.id,
                                    progress = progress,
                                    accent = accent,
                                    onCard = onCard,
                                    enabled = enabled,
                                    showReminderLabel = showReminderLabel,
                                    onCircleTap = {
                                        if (pendingId == todo.id) {
                                            // 双击确认完成。
                                            pendingId = null
                                            scope.launch { TodoCenter.toggleTodo(todo.id, true) }
                                        } else {
                                            pendingId = todo.id
                                        }
                                    },
                                    onOpen = { openTodoDialog(todo.id) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(TodoRowH),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 组头行：组名 + 已完成/总数，点按进待办列表页（子项仍逐行展示/可完成）。 */
@Composable
private fun TodoGroupHeaderRow(
    unit: TodoUnit,
    onCard: Color,
    enabled: Boolean,
    onOpen: () -> Unit,
) {
    val title = unit.title?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.grid_panel_todo_group_default_title)
    val done = unit.todos.count { it.done }
    Text(
        text = stringResource(R.string.grid_panel_todo_group_progress, title, done, unit.todos.size),
        modifier = Modifier
            .fillMaxWidth()
            .height(TodoGroupHeaderH)
            .then(
                if (enabled) {
                    Modifier
                        .pressClickable(onClick = onOpen)
                        .semantics { contentDescription = title }
                } else {
                    Modifier
                },
            ),
        style = MaterialTheme.typography.labelSmall,
        color = onCard.copy(alpha = 0.7f),
        fontSize = 10.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 一行待办：左圆点（双击确认完成）+ 右文字（点条目进编辑弹窗），两目标分离。 */
@Composable
private fun TodoRow(
    todo: TodoItem,
    now: Long,
    pending: Boolean,
    progress: Float,
    accent: Color,
    onCard: Color,
    enabled: Boolean,
    showReminderLabel: Boolean,
    onCircleTap: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openDesc = stringResource(R.string.grid_panel_todo_open, todo.text)
    Row(
        modifier = modifier
            .then(
                if (enabled) {
                    Modifier
                        .pressClickable(onClick = onOpen)
                        .semantics { contentDescription = openDesc }
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TodoCheckCircle(
            pending = pending,
            progress = progress,
            accent = accent,
            onCard = onCard,
            enabled = enabled,
            onClick = onCircleTap,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = todo.text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = onCard,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        todo.reminder?.let { reminder ->
            // 与待办页同一套三态色调：过期红 / 今明主色 / 其它中性。
            val tint = when (reminder.tone(now)) {
                ReminderTone.Overdue -> MaterialTheme.colorScheme.error
                ReminderTone.Soon -> MaterialTheme.colorScheme.primary
                ReminderTone.Neutral -> onCard.copy(alpha = 0.7f)
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = LunoIcons.Alarm.vector,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = tint,
            )
            // 窄宽时只留闹钟图标、隐藏时间文案，把宽度让回正文，避免正文被时间全挡住。
            if (showReminderLabel) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = TodoReminderFormat.label(LocalContext.current, reminder, now),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    fontSize = 9.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 圆点：空心描边（双击确认，倒计时 = 主色进度环）。 */
@Composable
private fun TodoCheckCircle(
    pending: Boolean,
    progress: Float,
    accent: Color,
    onCard: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val circleSize = 22.dp
    val strokeWidth = 2.dp
    val completeDesc = stringResource(R.string.grid_panel_todo_complete)
    Box(
        modifier = modifier
            .size(circleSize)
            .clip(CircleShape)
            .then(
                if (enabled) {
                    Modifier
                        .pressClickable(onClick = onClick)
                        .semantics { contentDescription = completeDesc }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (pending) {
            Canvas(Modifier.size(circleSize)) {
                drawConfirmRing(
                    progress = progress,
                    accent = accent,
                    track = onCard.copy(alpha = 0.25f),
                    strokeWidth = strokeWidth.toPx(),
                )
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(strokeWidth, onCard.copy(alpha = 0.4f), CircleShape),
            )
        }
    }
}
