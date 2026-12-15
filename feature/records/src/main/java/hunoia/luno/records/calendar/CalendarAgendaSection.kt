package hunoia.luno.records.calendar

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import hunoia.luno.bridge.system.CalendarStore
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.records.R
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.permission.rememberPermissionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 日程列表最多展示条数（避免一次渲染过多）。 */
private const val AgendaDisplayLimit = 50

/**
 * 记录中心「接下来日程」section 的状态持有者（§8.4：状态与领域逻辑同模块）。
 *
 * 只读系统日历（经 [CalendarStore]），按需在 IO 线程查询；排除自己的镜像日历，避免待办重复展示。
 */
class CalendarAgendaState internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var events by mutableStateOf<List<CalendarStore.CalendarEvent>>(emptyList())
        private set

    var loaded by mutableStateOf(false)
        private set

    private var loading = false

    fun refresh(daysAhead: Int) {
        if (!CalendarStore.hasReadPermission(context)) {
            events = emptyList()
            loaded = true
            return
        }
        if (loading) return
        loading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val end = now + daysAhead.toLong() * 86_400_000L
                val exclude = CalendarStore.findLunoCalendarId(context)
                CalendarStore.queryInstances(context, now, end, limit = 100, excludeCalendarId = exclude)
                    .upcomingAgenda(now)
                    .take(AgendaDisplayLimit)
            }
            events = result
            loaded = true
            loading = false
        }
    }
}

@Composable
fun rememberCalendarAgendaState(): CalendarAgendaState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context) { CalendarAgendaState(context, scope) }
}

/**
 * 记录中心「接下来日程」区块：按天分组显示未来 [daysAhead] 天内的系统日历事件。
 * 未授权时给一行授权入口；点击事件打开系统日历；行尾「转待办」生成本地待办（标记为日历导入）。
 */
@Composable
fun CalendarAgendaSection(
    state: CalendarAgendaState,
    daysAhead: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permission = rememberPermissionState(android.Manifest.permission.READ_CALENDAR)
    val zone = remember { ZoneId.systemDefault() }
    val locale = remember { Locale.getDefault() }
    val timeFormat = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd HHmm"), locale)
    }
    val allDayFormat = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    }
    val dayFormat = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd EEE"), locale)
    }

    LaunchedEffect(permission.isGranted, daysAhead) {
        state.refresh(daysAhead)
    }

    // 系统日历变化时刷新（事件驱动，不做轮询）。
    DisposableEffect(permission.isGranted) {
        val watcher = if (permission.isGranted) {
            CalendarStore.watchEvents(context) { state.refresh(daysAhead) }
        } else {
            null
        }
        onDispose { watcher?.stop() }
    }

    // 从系统设置 / 日历回来时刷新。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, permission.isGranted) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && permission.isGranted) state.refresh(daysAhead)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openEvent(eventId: Long) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, CalendarStore.eventViewUri(eventId))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { showToast(R.string.record_calendar_open_failed) }
    }

    fun importAsTodo(event: CalendarStore.CalendarEvent) {
        val dateTime = Instant.ofEpochMilli(event.beginMillis).atZone(zone)
        val day = dateTime.toLocalDate().toEpochDay()
        val reminder = if (!event.allDay && event.beginMillis > System.currentTimeMillis()) {
            TodoReminder(day = day, minuteOfDay = dateTime.hour * 60 + dateTime.minute)
        } else {
            null
        }
        val todo = TodoItem(
            text = event.title,
            reminder = reminder,
            dueDay = day,
            importedFromCalendar = true,
            createdAt = System.currentTimeMillis(),
        )
        scope.launch {
            TodoCenter.addTodo(todo)
            showToast(R.string.record_calendar_imported)
        }
    }

    Column(modifier = modifier) {
        LunoSectionTitle(stringResource(R.string.record_calendar_title))
        if (!permission.isGranted) {
            group {
                row(
                    title = stringResource(R.string.record_calendar_grant),
                    icon = LunoIcons.DateRange,
                    onClick = { permission.launchPermissionRequest() },
                )
            }
            return@Column
        }
        if (!state.loaded) return@Column
        if (state.events.isEmpty()) {
            group {
                row(
                    title = stringResource(R.string.record_calendar_empty),
                    icon = LunoIcons.DateRange,
                    enabled = false,
                )
            }
            return@Column
        }
        val today = LocalDate.now(zone).toEpochDay()
        state.events.groupAgendaByDay(zone).forEach { (day, dayEvents) ->
            LunoSectionTitle(dayLabel(day, today, dayFormat))
            group {
                dayEvents.forEach { event ->
                    val timeText = if (event.allDay) {
                        Instant.ofEpochMilli(event.beginMillis).atZone(zone).format(allDayFormat)
                    } else {
                        Instant.ofEpochMilli(event.beginMillis).atZone(zone).format(timeFormat)
                    }
                    row(
                        title = event.title,
                        subtitle = agendaSubtitle(timeText, event.location),
                        icon = LunoIcons.DateRange,
                        onClick = { openEvent(event.eventId) },
                        trailing = {
                            PressTextButton(onClick = { importAsTodo(event) }) {
                                Text(stringResource(R.string.record_calendar_import_todo))
                            }
                        },
                        key = event.eventId,
                    )
                }
            }
        }
    }
}

@Composable
private fun dayLabel(day: Long, today: Long, dayFormat: DateTimeFormatter): String = when (day) {
    today -> stringResource(R.string.record_calendar_today)
    today + 1 -> stringResource(R.string.record_calendar_tomorrow)
    else -> dayFormat.format(LocalDate.ofEpochDay(day))
}
