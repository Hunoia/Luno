package hunoia.luno.records.calendar

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import hunoia.luno.bridge.system.CalendarStore
import hunoia.luno.config.model.records.CalendarConflictPolicy
import hunoia.luno.config.model.records.TodoConfig
import hunoia.luno.config.model.records.calendarEventHasReminder
import hunoia.luno.config.model.records.lunoReminderEnabled
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.reminder.todo.TodoReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

/** 一次同步的结果（供手动同步提示 / 状态展示）。 */
data class TodoCalendarSyncReport(
    val enabled: Boolean,
    val upserts: Int,
    val deletes: Int,
    val error: String? = null,
)

/** 最近一次同步的落盘状态。 */
data class LastCalendarSync(
    val atMillis: Long,
    val upserts: Int,
    val deletes: Int,
    val error: String?,
)

/**
 * 待办提醒 → 系统日历镜像（写进 Luno 待办专用本地日历）。
 *
 * 与 [TodoReminderScheduler] 同构：订阅待办配置流（防抖后）按最新配置对齐镜像事件。
 *
 * 设计要点（对齐成熟日历镜像做法）：
 * - 事件归属用 `CUSTOM_APP_URI = luno://todo/<id>` 标记，reconcile 时从 provider 认领既有事件、
 *   清理孤儿；SharedPreferences 只是缓存，清数据 / 重装后不再重复建。
 * - 差异同步：内容签名（标题 / 时间 / 提醒）未变且事件仍在 → 跳过写入。
 * - 需要 READ+WRITE：查询日历 / 认领要 READ，写入要 WRITE。
 * - 关闭同步时只清理镜像，不改待办配置。
 */
object TodoCalendarSync {

    private const val PREFS_NAME = "todo_calendar_sync_state"
    private const val KEY_EVENT_PREFIX = "event_"
    private const val KEY_SIG_PREFIX = "sig_"
    private const val KEY_LAST_AT = "last_sync_at"
    private const val KEY_LAST_UPSERTS = "last_upserts"
    private const val KEY_LAST_DELETES = "last_deletes"
    private const val KEY_LAST_ERROR = "last_error"
    private const val DEBOUNCE_MS = 300L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observing = AtomicBoolean(false)
    private val lock = Any()

    fun startObserving(context: Context) {
        if (!observing.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch {
            TodoCenter.todoConfig.collectLatest { config ->
                // 连发编辑合并：delay 可取消，只有最后一次配置会真正跑。
                delay(DEBOUNCE_MS)
                reconcile(app, config)
            }
        }
    }

    /** 该待办当前是否有日历镜像（「仅日历」抑制 Luno 提醒的判据）。 */
    fun hasMirror(context: Context, todoId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_EVENT_PREFIX + todoId, null) != null
    }

    /** 手动「立即同步」：读最新配置后在 IO 线程跑一次。 */
    suspend fun syncNow(context: Context): TodoCalendarSyncReport {
        val app = context.applicationContext
        val config = runCatching { TodoCenter.getTodoConfig() }.getOrNull()
            ?: return TodoCalendarSyncReport(enabled = false, upserts = 0, deletes = 0, error = "读取待办配置失败")
        return withContext(Dispatchers.IO) { reconcile(app, config) }
    }

    fun lastSync(context: Context): LastCalendarSync? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val at = prefs.getLong(KEY_LAST_AT, 0L)
        if (at == 0L) return null
        return LastCalendarSync(
            atMillis = at,
            upserts = prefs.getInt(KEY_LAST_UPSERTS, 0),
            deletes = prefs.getInt(KEY_LAST_DELETES, 0),
            error = prefs.getString(KEY_LAST_ERROR, null),
        )
    }

    /** 按当前配置对齐系统日历里的镜像事件（幂等）。 */
    fun reconcile(context: Context, config: TodoConfig): TodoCalendarSyncReport {
        val app = context.applicationContext
        synchronized(lock) {
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val read = CalendarStore.hasReadPermission(app)
            val write = CalendarStore.hasWritePermission(app)
            val enabled = config.calendarSyncEnabled && read && write
            val withReminder = config.calendarReminderMode.calendarEventHasReminder
            val reminderMinutes = config.calendarReminderLeadMinutes
            val conflictCalendarWins = config.calendarConflictPolicy == CalendarConflictPolicy.CALENDAR_WINS

            // 认领 provider 里的既有事件 + 记录现存事件集合（仅在启用且双权限时）。
            var calendarId: Long? = null
            var entries: List<CalendarStore.CalendarEntry> = emptyList()
            if (enabled) {
                calendarId = CalendarStore.ensureLunoCalendar(app)
                if (calendarId != null) {
                    entries = CalendarStore.queryCalendarEntries(app, calendarId)
                }
            }
            val known = readEventIds(prefs)
            entries.forEach { entry ->
                CalendarStore.todoIdFromCustomAppUri(entry.customAppUri)?.let { known[it] = entry.eventId }
            }
            val existingIds = entries.map { it.eventId }.toSet()

            val zone = ZoneId.systemDefault()
            val todos = config.todos.map { todo ->
                TodoCalendarTodo(
                    id = todo.id,
                    text = todo.text,
                    reminderMillis = todo.reminder?.toEpochMillis(zone),
                    done = todo.done,
                    importedFromCalendar = todo.importedFromCalendar,
                    eventId = known[todo.id],
                )
            }
            val plan = planTodoCalendarSync(todos, enabled, withReminder, reminderMinutes)

            // 孤儿：日历里存在、但当前不该镜像的事件（含没有归属 uri 的历史事件）。
            val desiredIds = if (enabled) {
                todos.filter { !it.done && !it.importedFromCalendar && it.reminderMillis != null }
                    .map { it.id }
                    .toSet()
            } else {
                emptySet()
            }
            val orphanEntries = entries.filter { entry ->
                val todoId = CalendarStore.todoIdFromCustomAppUri(entry.customAppUri)
                todoId == null || todoId !in desiredIds
            }
            val orphanIds = orphanEntries.map { it.eventId }.toSet()

            val deleteIds = (plan.deletes.map { it.eventId } + orphanIds).toSet()
            if (deleteIds.isNotEmpty()) CalendarStore.deleteEvents(app, deleteIds.toList())
            prefs.edit {
                plan.deletes.forEach { delete ->
                    remove(KEY_EVENT_PREFIX + delete.todoId)
                    remove(KEY_SIG_PREFIX + delete.todoId)
                }
                orphanEntries.forEach { entry ->
                    CalendarStore.todoIdFromCustomAppUri(entry.customAppUri)?.let { todoId ->
                        remove(KEY_EVENT_PREFIX + todoId)
                        remove(KEY_SIG_PREFIX + todoId)
                    }
                }
            }

            var upsertCount = 0
            var error: String? = null
            when {
                !enabled -> Unit

                calendarId == null -> {
                    error = "无法创建 Luno 待办日历"
                    LunoLog.w(LOG_TAG, "todo calendar sync: no writable Luno calendar, skip upserts")
                }

                else -> {
                    plan.upserts.forEach { upsert ->
                        if (applyUpsert(app, prefs, calendarId, upsert, withReminder, reminderMinutes, existingIds, conflictCalendarWins)) {
                            upsertCount++
                        }
                    }
                }
            }

            val report = TodoCalendarSyncReport(
                enabled = enabled,
                upserts = upsertCount,
                deletes = deleteIds.size,
                error = error,
            )
            writeLastSync(prefs, report)
            LunoLog.i(
                LOG_TAG,
                "todo calendar sync: upserts=$upsertCount deletes=${deleteIds.size} enabled=$enabled",
            )
            // 「仅日历」：镜像（及 marker）落定后让提醒调度器重算，收起 Luno 自身提醒。
            if (!config.calendarReminderMode.lunoReminderEnabled) {
                TodoReminderScheduler.rescheduleAll(app)
            }
            return report
        }
    }

    private fun applyUpsert(
        app: Context,
        prefs: SharedPreferences,
        calendarId: Long,
        upsert: CalendarUpsert,
        withReminder: Boolean,
        reminderMinutes: Int,
        existingIds: Set<Long>,
        conflictCalendarWins: Boolean,
    ): Boolean {
        val existingId = upsert.eventId
        val signature = signature(upsert, withReminder, reminderMinutes)
        val storedSignature = prefs.getString(KEY_SIG_PREFIX + upsert.todoId, null)
        // 只有「确认仍存在 + 内容未变」才跳过；provider 查询瞬时为空时仍会尝试 update，
        // 避免误判为不存在而重复插入。
        if (existingId != null && existingId in existingIds && storedSignature == signature) return false

        if (existingId != null) {
            if (conflictCalendarWins && CalendarStore.isEventDirty(app, existingId)) {
                // 日历优先：用户在日历里改过，跳过覆盖，并记下签名避免每次重试。
                prefs.edit { putString(KEY_SIG_PREFIX + upsert.todoId, signature) }
                return false
            }
            val updated = CalendarStore.updateEvent(
                app,
                existingId,
                upsert.title,
                upsert.beginMillis,
                upsert.endMillis,
                withReminder,
                reminderMinutes,
            )
            if (updated) {
                prefs.edit { putString(KEY_SIG_PREFIX + upsert.todoId, signature) }
                return true
            }
            // 事件被外部删除：重建。
        }

        val newId = CalendarStore.insertEvent(
            app,
            calendarId,
            upsert.title,
            upsert.beginMillis,
            upsert.endMillis,
            withReminder,
            reminderMinutes,
            CalendarStore.customAppUri(upsert.todoId),
        )
        if (newId != null) {
            prefs.edit {
                putString(KEY_EVENT_PREFIX + upsert.todoId, newId.toString())
                putString(KEY_SIG_PREFIX + upsert.todoId, signature)
            }
            return true
        }
        if (existingId != null) {
            prefs.edit {
                remove(KEY_EVENT_PREFIX + upsert.todoId)
                remove(KEY_SIG_PREFIX + upsert.todoId)
            }
        }
        return false
    }

    private fun readEventIds(prefs: SharedPreferences): HashMap<String, Long> {
        val known = HashMap<String, Long>()
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(KEY_EVENT_PREFIX) && value is String) {
                value.toLongOrNull()?.let { known[key.removePrefix(KEY_EVENT_PREFIX)] = it }
            }
        }
        return known
    }

    private fun signature(upsert: CalendarUpsert, withReminder: Boolean, reminderMinutes: Int): String = "${upsert.title}\u0001${upsert.beginMillis}\u0001${upsert.endMillis}\u0001$withReminder\u0001$reminderMinutes"

    private fun writeLastSync(prefs: SharedPreferences, report: TodoCalendarSyncReport) {
        prefs.edit {
            putLong(KEY_LAST_AT, System.currentTimeMillis())
            putInt(KEY_LAST_UPSERTS, report.upserts)
            putInt(KEY_LAST_DELETES, report.deletes)
            if (report.error != null) putString(KEY_LAST_ERROR, report.error) else remove(KEY_LAST_ERROR)
        }
    }
}
