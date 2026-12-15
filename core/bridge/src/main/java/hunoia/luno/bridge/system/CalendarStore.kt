package hunoia.luno.bridge.system

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import hunoia.luno.core.LunoLog
import java.util.TimeZone

/**
 * 系统日历的平台唯一入口（architecture §8.3「平台 API 只走 bridge」）。
 *
 * 读实例 / 建并维护一个独立的本地日历 / 增删改事件，全部收口在这里；上层
 * （快速搜索、记录域）只消费本对象，不再直接 import `CalendarContract`。
 *
 * 所有方法都吞异常：无权限、ROM 拒绝建本地日历、provider 异常一律返回空值并记日志，
 * 绝不把异常抛给调用方（后台同步与 UI 读取都不能崩）。
 */
object CalendarStore {

    /** Luno 待办镜像专用的独立本地日历显示名（用户可见）。 */
    const val LUNO_CALENDAR_NAME = "Luno 待办"

    /** 事件在日历里显示时的来源说明。 */
    const val EVENT_DESCRIPTION = "来自 Luno 待办"

    /** 事件归属标记前缀：`luno://todo/<todoId>`，用于认领 / 孤儿清理。 */
    const val CUSTOM_APP_URI_PREFIX = "luno://todo/"

    private const val LUNO_ACCOUNT_NAME = "Luno"
    private const val TAG = "CalendarStore"

    /** 系统日历里的一个日程实例。纯数据，不含平台类型。 */
    data class CalendarEvent(
        val eventId: Long,
        val calendarId: Long,
        val title: String,
        val location: String,
        val beginMillis: Long,
        val endMillis: Long,
        val allDay: Boolean,
        val canceled: Boolean = false,
    )

    /** 一个可写日历（供选择；MVP 只用自动创建的本地日历）。 */
    data class WritableCalendar(
        val id: Long,
        val displayName: String,
        val accountName: String,
    )

    /** 日历里一条事件的最小标识（认领 / 孤儿清理用）。 */
    data class CalendarEntry(
        val eventId: Long,
        val customAppUri: String?,
    )

    /** 观察系统日历变化的句柄；[stop] 注销。 */
    class CalendarWatcher internal constructor(
        private val resolver: android.content.ContentResolver,
        private val observer: ContentObserver,
    ) {
        fun stop() {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }

    fun customAppUri(todoId: String): String = CUSTOM_APP_URI_PREFIX + todoId

    fun todoIdFromCustomAppUri(uri: String?): String? = uri
        ?.takeIf { it.startsWith(CUSTOM_APP_URI_PREFIX) }
        ?.removePrefix(CUSTOM_APP_URI_PREFIX)
        ?.takeIf { it.isNotEmpty() }

    /** 事件在系统日历里的可查看 Uri（供上层构造 ACTION_VIEW，不必 import CalendarContract）。 */
    fun eventViewUri(eventId: Long): android.net.Uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)

    fun hasReadPermission(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CALENDAR,
    ) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_CALENDAR,
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * 查询 [beginMillis, endMillis] 区间内的日程实例，按开始时间升序，最多 [limit] 条。
     * 无 READ_CALENDAR 直接返回空（调用方据此展示授权行）。[excludeCalendarId] 用于排除
     * 自己的镜像日历（记录中心日程不该重复展示镜像的待办事件）。
     */
    fun queryInstances(
        context: Context,
        beginMillis: Long,
        endMillis: Long,
        limit: Int = 500,
        excludeCalendarId: Long? = null,
    ): List<CalendarEvent> {
        if (!hasReadPermission(context)) return emptyList()
        val out = ArrayList<CalendarEvent>()
        runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, beginMillis)
            ContentUris.appendId(builder, endMillis)
            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.STATUS,
            )
            val selection = excludeCalendarId?.let { "${CalendarContract.Instances.CALENDAR_ID} != ?" }
            val args = excludeCalendarId?.let { arrayOf(it.toString()) }
            context.contentResolver.query(
                builder.build(),
                projection,
                selection,
                args,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                val idIdx = c.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val calIdx = c.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
                val tIdx = c.getColumnIndex(CalendarContract.Instances.TITLE)
                val lIdx = c.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val bIdx = c.getColumnIndex(CalendarContract.Instances.BEGIN)
                val eIdx = c.getColumnIndex(CalendarContract.Instances.END)
                val aIdx = c.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val sIdx = c.getColumnIndex(CalendarContract.Instances.STATUS)
                while (c.moveToNext() && out.size < limit) {
                    val title = c.getString(tIdx)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    out.add(
                        CalendarEvent(
                            eventId = c.getLong(idIdx),
                            calendarId = c.getLong(calIdx),
                            title = title,
                            location = c.getString(lIdx)?.trim().orEmpty(),
                            beginMillis = c.getLong(bIdx),
                            endMillis = c.getLong(eIdx),
                            allDay = c.getInt(aIdx) == 1,
                            canceled = c.getInt(sIdx) == CalendarContract.Events.STATUS_CANCELED,
                        ),
                    )
                }
            }
        }.onFailure { LunoLog.w(TAG, "queryInstances failed: ${it.message}") }
        return out
    }

    /** 可写日历列表（CAL_ACCESS >= CONTRIBUTOR 且可见）。MVP 未强制使用，留作扩展。 */
    fun queryWritableCalendars(context: Context): List<WritableCalendar> {
        if (!hasReadPermission(context)) return emptyList()
        val out = ArrayList<WritableCalendar>()
        runCatching {
            val projection = arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
            )
            val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
            val args = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                args,
                "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )?.use { c ->
                val idIdx = c.getColumnIndex(CalendarContract.Calendars._ID)
                val nIdx = c.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val aIdx = c.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
                while (c.moveToNext()) {
                    out.add(
                        WritableCalendar(
                            id = c.getLong(idIdx),
                            displayName = c.getString(nIdx).orEmpty(),
                            accountName = c.getString(aIdx).orEmpty(),
                        ),
                    )
                }
            }
        }.onFailure { LunoLog.w(TAG, "queryWritableCalendars failed: ${it.message}") }
        return out
    }

    /** 只读查找 Luno 待办日历 id（记录中心排除镜像事件用；无则 null）。 */
    fun findLunoCalendarId(context: Context): Long? {
        if (!hasReadPermission(context)) return null
        return runCatching { queryLunoCalendarId(context) }
            .onFailure { LunoLog.w(TAG, "findLunoCalendarId failed: ${it.message}") }
            .getOrNull()
    }

    /**
     * 找到（或按需创建）Luno 待办专用的本地日历，返回日历 id。
     * 需要 READ+WRITE（查询 Calendars 要 READ，创建要 WRITE）；否则返回 null。
     */
    fun ensureLunoCalendar(context: Context): Long? {
        if (!hasReadPermission(context) || !hasWritePermission(context)) return null
        runCatching {
            queryLunoCalendarId(context)?.let { return it }
        }
        return runCatching {
            val values = ContentValues().apply {
                put(CalendarContract.Calendars.ACCOUNT_NAME, LUNO_ACCOUNT_NAME)
                put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                put(CalendarContract.Calendars.NAME, "luno_todo")
                put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, LUNO_CALENDAR_NAME)
                put(CalendarContract.Calendars.CALENDAR_COLOR, 0xFF4285F4.toInt())
                put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
                put(CalendarContract.Calendars.OWNER_ACCOUNT, LUNO_ACCOUNT_NAME)
                put(CalendarContract.Calendars.SYNC_EVENTS, 0)
            }
            val uri = CalendarContract.Calendars.CONTENT_URI.buildUpon()
                .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, LUNO_ACCOUNT_NAME)
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                .build()
            context.contentResolver.insert(uri, values)?.let { ContentUris.parseId(it) }
        }.onFailure { LunoLog.w(TAG, "ensureLunoCalendar failed: ${it.message}") }.getOrNull()
    }

    private fun queryLunoCalendarId(context: Context): Long? {
        val projection = arrayOf(CalendarContract.Calendars._ID)
        val selection = "${CalendarContract.Calendars.ACCOUNT_TYPE} = ? AND " +
            "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} = ?"
        val args = arrayOf(CalendarContract.ACCOUNT_TYPE_LOCAL, LUNO_CALENDAR_NAME)
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return null
    }

    /** 列出某个日历里的全部事件（含归属 uri），用于认领与孤儿清理。 */
    fun queryCalendarEntries(context: Context, calendarId: Long): List<CalendarEntry> {
        if (!hasReadPermission(context)) return emptyList()
        val out = ArrayList<CalendarEntry>()
        runCatching {
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.CUSTOM_APP_URI,
            )
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0",
                arrayOf(calendarId.toString()),
                null,
            )?.use { c ->
                val idIdx = c.getColumnIndex(CalendarContract.Events._ID)
                val uIdx = c.getColumnIndex(CalendarContract.Events.CUSTOM_APP_URI)
                while (c.moveToNext()) {
                    out.add(CalendarEntry(eventId = c.getLong(idIdx), customAppUri = c.getString(uIdx)))
                }
            }
        }.onFailure { LunoLog.w(TAG, "queryCalendarEntries failed: ${it.message}") }
        return out
    }

    /**
     * 在 [calendarId] 里插入一条事件，返回新事件 id。
     * [customAppUri] 写入 `CUSTOM_APP_URI` 作为归属标记；[withReminder] + [reminderMinutes] 控制提醒。
     */
    fun insertEvent(
        context: Context,
        calendarId: Long,
        title: String,
        beginMillis: Long,
        endMillis: Long,
        withReminder: Boolean,
        reminderMinutes: Int,
        customAppUri: String?,
    ): Long? {
        if (!hasWritePermission(context)) return null
        return runCatching {
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DESCRIPTION, EVENT_DESCRIPTION)
                put(CalendarContract.Events.DTSTART, beginMillis)
                put(CalendarContract.Events.DTEND, endMillis)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                put(CalendarContract.Events.HAS_ALARM, if (withReminder) 1 else 0)
                if (customAppUri != null) {
                    put(CalendarContract.Events.CUSTOM_APP_PACKAGE, context.packageName)
                    put(CalendarContract.Events.CUSTOM_APP_URI, customAppUri)
                }
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: return null
            val eventId = ContentUris.parseId(uri)
            if (withReminder) insertReminder(context, eventId, reminderMinutes)
            eventId
        }.onFailure { LunoLog.w(TAG, "insertEvent failed: ${it.message}") }.getOrNull()
    }

    /** 给事件加一条提醒（METHOD_ALERT，提前 [minutes] 分钟）。 */
    private fun insertReminder(context: Context, eventId: Long, minutes: Int) {
        runCatching {
            val reminder = ContentValues().apply {
                put(CalendarContract.Reminders.EVENT_ID, eventId)
                put(CalendarContract.Reminders.MINUTES, minutes.coerceIn(0, 1440))
                put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
            }
            context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminder)
        }.onFailure { LunoLog.w(TAG, "insert reminder failed: ${it.message}") }
    }

    /** 更新事件的时间 / 标题与提醒；事件已不存在时返回 false。 */
    fun updateEvent(
        context: Context,
        eventId: Long,
        title: String,
        beginMillis: Long,
        endMillis: Long,
        withReminder: Boolean,
        reminderMinutes: Int,
    ): Boolean {
        if (!hasWritePermission(context)) return false
        return runCatching {
            val values = ContentValues().apply {
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DTSTART, beginMillis)
                put(CalendarContract.Events.DTEND, endMillis)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                put(CalendarContract.Events.HAS_ALARM, if (withReminder) 1 else 0)
            }
            val updated = context.contentResolver.update(
                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId),
                values,
                null,
                null,
            ) > 0
            if (updated) reconcileReminder(context, eventId, withReminder, reminderMinutes)
            updated
        }.onFailure { LunoLog.w(TAG, "updateEvent failed: ${it.message}") }.getOrDefault(false)
    }

    /** 让事件的提醒与期望一致：先清旧提醒，需要时再插一条。 */
    private fun reconcileReminder(context: Context, eventId: Long, withReminder: Boolean, minutes: Int) {
        runCatching {
            context.contentResolver.delete(
                CalendarContract.Reminders.CONTENT_URI,
                "${CalendarContract.Reminders.EVENT_ID} = ?",
                arrayOf(eventId.toString()),
            )
            if (withReminder) insertReminder(context, eventId, minutes)
        }.onFailure { LunoLog.w(TAG, "reconcile reminder failed: ${it.message}") }
    }

    /** 删除事件（同时带走其提醒）。 */
    fun deleteEvent(context: Context, eventId: Long): Boolean {
        if (!hasWritePermission(context)) return false
        return runCatching {
            context.contentResolver.delete(
                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId),
                null,
                null,
            ) > 0
        }.onFailure { LunoLog.w(TAG, "deleteEvent failed: ${it.message}") }.getOrDefault(false)
    }

    /** 批量删除（一次事务，避免逐条 IPC）。 */
    fun deleteEvents(context: Context, eventIds: List<Long>): Int {
        if (eventIds.isEmpty() || !hasWritePermission(context)) return 0
        return runCatching {
            val ops = eventIds.map { id ->
                ContentProviderOperation
                    .newDelete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id))
                    .build()
            }
            context.contentResolver.applyBatch(CalendarContract.AUTHORITY, ArrayList(ops)).size
        }.onFailure { LunoLog.w(TAG, "deleteEvents failed: ${it.message}") }.getOrDefault(0)
    }

    /** 事件是否被外部（非同步适配器）修改过；「日历优先」冲突策略用。 */
    fun isEventDirty(context: Context, eventId: Long): Boolean {
        if (!hasReadPermission(context)) return false
        return runCatching {
            context.contentResolver.query(
                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId),
                arrayOf(CalendarContract.Events.DIRTY),
                null,
                null,
                null,
            )?.use { c -> c.moveToFirst() && c.getInt(0) != 0 } ?: false
        }.onFailure { LunoLog.w(TAG, "isEventDirty failed: ${it.message}") }.getOrDefault(false)
    }

    /** 观察系统日历事件变化；变化回调在主线程。无 READ 权限返回 null。 */
    fun watchEvents(context: Context, onChange: () -> Unit): CalendarWatcher? {
        if (!hasReadPermission(context)) return null
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                onChange()
            }
        }
        return runCatching {
            resolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
            CalendarWatcher(resolver, observer)
        }.onFailure { LunoLog.w(TAG, "watchEvents failed: ${it.message}") }.getOrNull()
    }
}
