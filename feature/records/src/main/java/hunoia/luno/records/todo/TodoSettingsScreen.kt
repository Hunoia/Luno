package hunoia.luno.records.todo

import android.Manifest
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.CalendarConflictPolicy
import hunoia.luno.config.model.records.CalendarReminderMode
import hunoia.luno.config.model.records.calendarEventHasReminder
import hunoia.luno.records.R
import hunoia.luno.records.calendar.TodoCalendarSync
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.ui.SnoozeDurationDialog
import hunoia.luno.records.ui.snoozeDurationLabel
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoSelectableRow
import hunoia.luno.ui.component.row.segmentedShape
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.permission.rememberPermissionState
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlinx.coroutines.launch

/**
 * 待办设置页：通知（推迟时长）+ 已完成（保留天数 / 清空已完成）。
 *
 * 与执行面（[TodoListContent]）分开；所有设置写回走 [TodoCenter] 门面。
 * 降低保留天数会立即裁剪旧数据，裁剪数量 > 0 时先确认（避免误删）。
 */
@Composable
fun TodoSettingsScreen(
    onBack: () -> Unit,
) {
    val config by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 同步需要 READ（查日历 / 认领）+ WRITE（写事件）；日程只需 READ。分开的状态避免互相干扰。
    val syncReadPermission = rememberPermissionState(Manifest.permission.READ_CALENDAR)
    val syncWritePermission = rememberPermissionState(Manifest.permission.WRITE_CALENDAR)
    val agendaPermission = rememberPermissionState(Manifest.permission.READ_CALENDAR)
    val syncGranted = syncReadPermission.isGranted && syncWritePermission.isGranted
    var pendingSyncEnable by remember { mutableStateOf(false) }
    var pendingAgendaEnable by remember { mutableStateOf(false) }

    LaunchedEffect(pendingSyncEnable, syncReadPermission.isGranted, syncWritePermission.isGranted) {
        if (!pendingSyncEnable) return@LaunchedEffect
        when {
            syncGranted -> {
                TodoCenter.setCalendarSyncEnabled(true)
                pendingSyncEnable = false
            }

            !syncReadPermission.isGranted -> syncReadPermission.launchPermissionRequest()

            !syncWritePermission.isGranted -> syncWritePermission.launchPermissionRequest()
        }
    }
    LaunchedEffect(pendingAgendaEnable, agendaPermission.isGranted) {
        if (!pendingAgendaEnable) return@LaunchedEffect
        if (agendaPermission.isGranted) {
            TodoCenter.setCalendarAgendaEnabled(true)
            pendingAgendaEnable = false
        } else {
            agendaPermission.launchPermissionRequest()
        }
    }

    var lastSync by remember { mutableStateOf(TodoCalendarSync.lastSync(context)) }
    val lastSyncText = lastSync?.let { sync ->
        if (sync.error != null) {
            stringResource(R.string.todo_calendar_sync_status_error, sync.error)
        } else {
            stringResource(R.string.todo_calendar_sync_status, sync.upserts, sync.deletes)
        }
    } ?: stringResource(R.string.todo_calendar_sync_never)
    // 同步结果 toast 在协程里拼：这里先取配置感知的模板，避免 LocalContext 读资源。
    val syncFailedFormat = stringResource(R.string.todo_calendar_sync_failed)
    val syncDoneFormat = stringResource(R.string.todo_calendar_sync_done)

    var showSnooze by remember { mutableStateOf(false) }
    var showRetentionSheet by remember { mutableStateOf(false) }
    var showReminderModeSheet by remember { mutableStateOf(false) }
    var showLeadSheet by remember { mutableStateOf(false) }
    // 待确认的降档（天数 + 会被裁掉的条数一起冻结）；null = 无待确认裁剪。
    // 条数在点选那一刻算一次并随弹层走，弹层文案不会因重组 / 时间流逝而变。
    var pruneConfirm by remember { mutableStateOf<PruneConfirm?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    fun applyRetention(days: Int) {
        val toDelete = config.countPrunable(System.currentTimeMillis(), days)
        if (toDelete > 0) {
            pruneConfirm = PruneConfirm(days = days, count = toDelete)
        } else {
            scope.launch { TodoCenter.setDoneRetentionDays(days) }
        }
    }

    LunoPage(
        title = stringResource(R.string.todo_settings_title),
        onBack = onBack,
        dialogs = {
            if (showSnooze) {
                SnoozeDurationDialog(
                    initialMinutes = config.reminderSnoozeMinutes,
                    onDismiss = { showSnooze = false },
                    onConfirm = { minutes ->
                        scope.launch { TodoCenter.setReminderSnoozeMinutes(minutes) }
                        showSnooze = false
                    },
                )
            }
            pruneConfirm?.let { pending ->
                ConfirmDialog(
                    title = stringResource(R.string.todo_done_retention),
                    text = pluralStringResource(R.plurals.todo_prune_confirm, pending.count, pending.count),
                    confirmLabel = stringResource(R.string.todo_prune_confirm_action),
                    destructive = true,
                    onDismissRequest = { pruneConfirm = null },
                    onConfirm = {
                        scope.launch { TodoCenter.setDoneRetentionDays(pending.days) }
                        pruneConfirm = null
                    },
                )
            }
            if (confirmClear) {
                ConfirmDialog(
                    title = stringResource(R.string.todo_clear_done),
                    text = stringResource(R.string.todo_clear_done_confirm),
                    confirmLabel = stringResource(R.string.todo_clear_done_action),
                    destructive = true,
                    onDismissRequest = { confirmClear = false },
                    onConfirm = {
                        scope.launch { TodoCenter.clearDoneTodos() }
                        confirmClear = false
                    },
                )
            }
        },
        sheets = {
            if (showRetentionSheet) {
                LunoSheet(
                    onDismissRequest = { showRetentionSheet = false },
                    title = stringResource(R.string.todo_done_retention),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        RetentionOptions.forEach { days ->
                            LunoSelectableRow(
                                title = pluralStringResource(R.plurals.todo_done_retention_value, days, days),
                                selected = config.doneRetentionDays == days,
                                singleSelect = true,
                                shape = segmentedShape(RetentionOptions.indexOf(days), RetentionOptions.size),
                                onSelectedChange = {
                                    showRetentionSheet = false
                                    applyRetention(days)
                                },
                            )
                        }
                    }
                }
            }
            if (showReminderModeSheet) {
                LunoSheet(
                    onDismissRequest = { showReminderModeSheet = false },
                    title = stringResource(R.string.todo_calendar_mode_title),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        ReminderModeOptions.forEach { mode ->
                            LunoSelectableRow(
                                title = stringResource(reminderModeLabelRes(mode)),
                                selected = config.calendarReminderMode == mode,
                                singleSelect = true,
                                shape = segmentedShape(ReminderModeOptions.indexOf(mode), ReminderModeOptions.size),
                                onSelectedChange = {
                                    showReminderModeSheet = false
                                    scope.launch { TodoCenter.setCalendarReminderMode(mode) }
                                },
                            )
                        }
                    }
                }
            }
            if (showLeadSheet) {
                LunoSheet(
                    onDismissRequest = { showLeadSheet = false },
                    title = stringResource(R.string.todo_calendar_lead_title),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = SheetContentTopPadding, bottom = PageGutter),
                    ) {
                        ReminderLeadOptions.forEach { minutes ->
                            LunoSelectableRow(
                                title = if (minutes <= 0) {
                                    stringResource(R.string.todo_calendar_lead_on_time)
                                } else {
                                    stringResource(R.string.todo_calendar_lead_minutes, minutes)
                                },
                                selected = config.calendarReminderLeadMinutes == minutes,
                                singleSelect = true,
                                shape = segmentedShape(ReminderLeadOptions.indexOf(minutes), ReminderLeadOptions.size),
                                onSelectedChange = {
                                    showLeadSheet = false
                                    scope.launch { TodoCenter.setCalendarReminderLeadMinutes(minutes) }
                                },
                            )
                        }
                    }
                }
            }
        },
    ) {
        column(bottomContentPadding = ContentBottom) {
            section(title = stringResource(R.string.todo_settings_group_notify)) {
                row(
                    title = stringResource(R.string.todo_reminder_setting),
                    subtitle = snoozeDurationLabel(config.reminderSnoozeMinutes),
                    onClick = { showSnooze = true },
                )
            }
            section(title = stringResource(R.string.todo_settings_group_done)) {
                row(
                    title = stringResource(R.string.todo_done_retention),
                    subtitle = pluralStringResource(R.plurals.todo_done_retention_value, config.doneRetentionDays, config.doneRetentionDays),
                    onClick = { showRetentionSheet = true },
                )
                row(
                    title = stringResource(R.string.todo_clear_done),
                    enabled = config.doneCount > 0,
                    onClick = { confirmClear = true },
                )
            }
            section(title = stringResource(R.string.todo_settings_group_calendar)) {
                switchRow(
                    title = stringResource(R.string.todo_calendar_sync_title),
                    subtitle = stringResource(R.string.todo_calendar_sync_subtitle),
                    checked = config.calendarSyncEnabled && syncGranted,
                    onCheckedChange = { want ->
                        if (want) {
                            if (syncGranted) {
                                scope.launch { TodoCenter.setCalendarSyncEnabled(true) }
                            } else {
                                pendingSyncEnable = true
                                if (!syncReadPermission.isGranted) {
                                    syncReadPermission.launchPermissionRequest()
                                } else {
                                    syncWritePermission.launchPermissionRequest()
                                }
                            }
                        } else {
                            pendingSyncEnable = false
                            scope.launch { TodoCenter.setCalendarSyncEnabled(false) }
                        }
                    },
                )
                row(
                    title = stringResource(R.string.todo_calendar_mode_title),
                    subtitle = stringResource(reminderModeLabelRes(config.calendarReminderMode)),
                    enabled = config.calendarSyncEnabled,
                    onClick = { if (config.calendarSyncEnabled) showReminderModeSheet = true },
                )
                row(
                    title = stringResource(R.string.todo_calendar_lead_title),
                    subtitle = reminderLeadLabel(config.calendarReminderLeadMinutes),
                    enabled = config.calendarSyncEnabled && config.calendarReminderMode.calendarEventHasReminder,
                    onClick = {
                        if (config.calendarSyncEnabled && config.calendarReminderMode.calendarEventHasReminder) {
                            showLeadSheet = true
                        }
                    },
                )
                switchRow(
                    title = stringResource(R.string.todo_calendar_conflict_title),
                    subtitle = stringResource(R.string.todo_calendar_conflict_subtitle),
                    checked = config.calendarConflictPolicy == CalendarConflictPolicy.CALENDAR_WINS,
                    enabled = config.calendarSyncEnabled,
                    onCheckedChange = { want ->
                        scope.launch {
                            TodoCenter.setCalendarConflictPolicy(
                                if (want) CalendarConflictPolicy.CALENDAR_WINS else CalendarConflictPolicy.TODO_WINS,
                            )
                        }
                    },
                )
                row(
                    title = stringResource(R.string.todo_calendar_sync_now),
                    subtitle = lastSyncText,
                    enabled = config.calendarSyncEnabled,
                    onClick = {
                        scope.launch {
                            val report = TodoCalendarSync.syncNow(context)
                            lastSync = TodoCalendarSync.lastSync(context)
                            showToast(
                                if (report.error != null) {
                                    String.format(syncFailedFormat, report.error)
                                } else {
                                    String.format(syncDoneFormat, report.upserts, report.deletes)
                                },
                            )
                        }
                    },
                )
                switchRow(
                    title = stringResource(R.string.todo_calendar_agenda_title),
                    subtitle = stringResource(R.string.todo_calendar_agenda_subtitle),
                    checked = config.calendarAgendaEnabled && agendaPermission.isGranted,
                    onCheckedChange = { want ->
                        if (want) {
                            if (agendaPermission.isGranted) {
                                scope.launch { TodoCenter.setCalendarAgendaEnabled(true) }
                            } else {
                                pendingAgendaEnable = true
                                agendaPermission.launchPermissionRequest()
                            }
                        } else {
                            pendingAgendaEnable = false
                            scope.launch { TodoCenter.setCalendarAgendaEnabled(false) }
                        }
                    },
                )
            }
        }
    }
}

/** 待确认的降档：天数 + 会被裁掉的条数（点选那一刻冻结）。 */
private data class PruneConfirm(val days: Int, val count: Int)

/** 保留天数档位（与计划定稿一致）；区间由 domain 的 [hunoia.luno.config.model.records.TodoDoneRetentionMinDays]
 * ..[hunoia.luno.config.model.records.TodoDoneRetentionMaxDays] 兜底。 */
private val RetentionOptions = listOf(1, 3, 7, 14, 30)

/** 提醒归属选项（展示顺序：双提醒 / 仅 Luno / 仅日历）。 */
private val ReminderModeOptions = listOf(
    CalendarReminderMode.BOTH,
    CalendarReminderMode.LUNO_ONLY,
    CalendarReminderMode.CALENDAR_ONLY,
)

private fun reminderModeLabelRes(mode: CalendarReminderMode): Int = when (mode) {
    CalendarReminderMode.BOTH -> R.string.todo_calendar_mode_both
    CalendarReminderMode.LUNO_ONLY -> R.string.todo_calendar_mode_luno
    CalendarReminderMode.CALENDAR_ONLY -> R.string.todo_calendar_mode_calendar
}

/** 提醒提前量档位（分钟）。 */
private val ReminderLeadOptions = listOf(0, 5, 10, 15, 30, 60)

@Composable
private fun reminderLeadLabel(minutes: Int): String = if (minutes <= 0) {
    stringResource(R.string.todo_calendar_lead_on_time)
} else {
    stringResource(R.string.todo_calendar_lead_minutes, minutes)
}
