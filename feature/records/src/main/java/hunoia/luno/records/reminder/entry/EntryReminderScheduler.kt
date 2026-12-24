package hunoia.luno.records.reminder.entry

import android.app.PendingIntent
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryMaxSnoozeMinutes
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.habitDayState
import hunoia.luno.config.model.records.hasCalendarSemantics
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.reminder.ReminderAlarms
import hunoia.luno.records.reminder.ReminderEngine
import hunoia.luno.records.reminder.habit.HabitReminderReceiver
import java.time.LocalDate
import java.time.ZoneId

/**
 * 记录项（Entry）提醒调度：到「应打卡日 / 今天该记录」的每个提醒时间槽弹常驻通知。
 *
 * 共用骨架见 [ReminderEngine] / [ReminderAlarms]（与 Todo 提醒一致）；本调度器只做
 * 记录项策略：多槽位、滑动间隔、休整日 / 逾期、跨日收起与补弹。
 *
 * 口径：
 * - 精确闹钟 [android.app.AlarmManager.setExactAndAllowWhileIdle]，API 31+ 先查 canScheduleExactAlarms，
 *   无精确权限或 [SecurityException] 时降级（统一在 `:core:bridge` 的 AlarmScheduler）。
 * - **每记录项 × 每提醒时间槽一个闹钟**；请求码含 entryId + 槽位，互不覆盖。
 * - 重排幂等：先按上次落盘的「已调度槽位」逐个取消，再按最新配置重排。
 * - 补弹：当天最近一个已过的提醒槽仍未完成时立即补弹一次；同一记录项同一天同一槽只补一次
 *   （落盘 lastNotifiedDay / lastNotifiedSlot）。
 * - 跨日：每天 0 点统一收起昨天的在屏通知，再按新的一天重排，常驻通知不跨天。
 *
 * 升级安全不变量（不得改）：[PREFS_NAME] / 各 key、[ACTION_REMINDER] 等 action 字符串、
 * 通知 id 种子 [NOTIFICATION_MAGIC]、请求码种子 [REQUEST_MAGIC]、已注册接收器类名
 * （见 `feature/records/AndroidManifest.xml` 的 [HabitReminderReceiver]）。
 */
object EntryReminderScheduler {

    const val ACTION_REMINDER = "hunoia.luno.action.HABIT_REMINDER"

    /** 通知 / 岛上的「+1」：给当天进度加一次（幂等）。 */
    const val ACTION_MARK_DONE = "hunoia.luno.action.HABIT_REMINDER_DONE"

    /** 通知 / 岛上的「推迟」请求：收起当前提醒，并在 N 分钟后重弹（N 来自记录项设置）。 */
    const val ACTION_SNOOZE = "hunoia.luno.action.HABIT_REMINDER_SNOOZE"

    /** 推迟到点：重算状态后重弹（已完成 / 休整日不再弹）。 */
    const val ACTION_SNOOZE_FIRE = "hunoia.luno.action.HABIT_REMINDER_SNOOZE_FIRE"

    /** 每日 0 点：收起前一天仍在屏的提醒，避免常驻通知跨到第二天。 */
    const val ACTION_EXPIRE = "hunoia.luno.action.HABIT_REMINDER_EXPIRE"
    const val EXTRA_ENTRY_ID = "hunoia.luno.extra.HABIT_REMINDER_ID"
    const val EXTRA_DAY = "hunoia.luno.extra.HABIT_REMINDER_DAY"
    const val EXTRA_SNOOZE_MINUTES = "hunoia.luno.extra.HABIT_REMINDER_SNOOZE_MINUTES"

    /** 提醒时间槽（当天分钟数）；「+1」/ 推迟 / 补弹都带上它，便于判断「更晚的槽是否已弹过」。 */
    const val EXTRA_SLOT = "hunoia.luno.extra.HABIT_REMINDER_SLOT"

    /** 与通知 id 同源的请求码种子（"HABT"）；与 entryId + 槽位异或避免跨记录项 / 跨槽碰撞。 */
    private const val REQUEST_MAGIC = 0x48414254

    /**
     * 通知 id 单独用另一套种子（"HBRT"）：早期版本按闹钟请求码发通知，那个 id 可能被
     * 「固定通知隐藏」snooze 过（系统会静默一年且重新 post 不会解除）。换 id 可绕过旧 snooze。
     */
    private const val NOTIFICATION_MAGIC = 0x48425254

    /** 跨日收口闹钟的固定请求码（"HABE"），与记录项请求码空间错开。 */
    private const val EXPIRY_REQUEST_CODE = 0x48414245

    /** 推迟闹钟请求码种子（"HABS"）：与每日提醒、通知 id、跨日收口都错开。 */
    private const val SNOOZE_REQUEST_MAGIC = 0x48414253

    /** 补弹闹钟给接收器留的缓冲，避免 setExact 的 now 已过期。 */
    private const val CATCH_UP_DELAY_MS = 500L

    /** 记录上次参与调度的记录项 id：删记录项后配置里查不到它，只能靠差集取消残留闹钟 / 通知。 */
    private const val PREFS_NAME = "habit_reminder_state"
    private const val KEY_KNOWN_IDS = "known_habit_ids"

    /** 每记录项上次调度的槽位集合（分钟数）；重排前逐个取消，避免改时间 / 删时间后残留。 */
    private const val KEY_SCHEDULED_SLOTS_PREFIX = "scheduled_slots_"

    /** 每个记录项最后一次真正弹过通知的 epochDay + 当时提醒时间槽（分钟）；同一槽同一天不重复补弹。 */
    private const val KEY_LAST_NOTIFIED_PREFIX = "last_notified_day_"
    private const val KEY_LAST_NOTIFIED_SLOT_PREFIX = "last_notified_slot_"

    private val engine = ReminderEngine<EntryConfig>(logName = "entry")

    /**
     * 订阅记录项配置：任何增删改 / 记录写入后按最新配置重排全部提醒（进程内一次）。
     * 覆盖编辑页保存、部件写入、通知「+1」等所有写入口，gridpanel 无需反向依赖 app。
     */
    fun startObserving(context: Context) {
        engine.startObserving(context, EntryCenter.config) { app, config ->
            rescheduleAll(app, config)
        }
    }

    /** 入口：加载配置后重排全部提醒（增删改 / 开关 / 开机 / 应用打开 / 提醒触发后）。 */
    fun rescheduleAll(context: Context) {
        engine.rescheduleAll(context, EntryCenter::getConfig) { app, config ->
            rescheduleAll(app, config)
        }
    }

    /** 同步重排：调用方已持有统一记录项配置（接收器触发后滚动到下一次用）。 */
    fun rescheduleAll(context: Context, config: EntryConfig) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toEpochDay()
        synchronized(engine.lock) {
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val reminderEntries = config.entries.filter { !it.archived && it.reminderTimes.isNotEmpty() }
            val currentIds = reminderEntries.map { it.id }.toSet()
            val knownIds = prefs.getStringSet(KEY_KNOWN_IDS, emptySet()).orEmpty()
            val scheduledIds = prefs.all.keys
                .filter { it.startsWith(KEY_SCHEDULED_SLOTS_PREFIX) }
                .map { it.removePrefix(KEY_SCHEDULED_SLOTS_PREFIX) }
                .toSet()
            // 上次调度过的所有槽位先取消；即使记录项已删 / 时间已改也收得干净。
            (currentIds + knownIds + scheduledIds).forEach { entryId ->
                scheduledSlots(prefs, entryId).forEach { slot -> cancelAlarm(app, entryId, slot) }
                prefs.edit { remove(scheduledKey(entryId)) }
            }
            (knownIds - currentIds).forEach { entryId ->
                cancelSnooze(app, entryId)
                EntryReminderNotifier.cancel(app, entryId)
                prefs.edit {
                    remove(lastNotifiedKey(entryId))
                    remove(lastNotifiedSlotKey(entryId))
                }
            }
            var anyReminder = false
            reminderEntries.forEach { entry ->
                val isCalendar = entry.hasCalendarSemantics
                // 直接复用同一份 EntryConfig：不再为每个提醒项复制 entries + 事件列表。
                val ledger = config.dayLedger(entry)
                val recordedToday = !isCalendar && config.eventsOfDay(entry.id, today).any {
                    it.text != null || it.value != null || it.values.isNotEmpty()
                }
                if (isCalendar) {
                    val state = habitDayState(
                        ledger.checks,
                        today,
                        entry.interval,
                        today,
                        entry.frequencyKind,
                        entry.timesPerWeek,
                        entry.weekdays,
                        ledger.skips,
                    )
                    if (state == HabitDayState.CHECKED || state == HabitDayState.SKIPPED) {
                        EntryReminderNotifier.cancel(app, entry.id)
                        cancelSnooze(app, entry.id)
                    }
                } else if (recordedToday) {
                    EntryReminderNotifier.cancel(app, entry.id)
                    cancelSnooze(app, entry.id)
                }
                val slots = entry.reminderTimes
                if (slots.isEmpty()) {
                    EntryReminderNotifier.cancel(app, entry.id)
                    cancelSnooze(app, entry.id)
                    return@forEach
                }
                anyReminder = true
                val lastNotified = prefs.getLong(lastNotifiedKey(entry.id), Long.MIN_VALUE)
                val lastSlot = prefs.getInt(lastNotifiedSlotKey(entry.id), Int.MIN_VALUE)
                val catchUpSlot = if (EntryReminderNotifier.isShowing(app, entry.id)) {
                    null
                } else if (isCalendar) {
                    EntryReminderPolicy.latestCatchUpSlot(
                        entry,
                        ledger.checks,
                        today,
                        now,
                        lastNotified,
                        lastSlot,
                        ledger.skips,
                    )
                } else {
                    EntryReminderPolicy.latestCatchUpSlotQuick(entry, recordedToday, today, now, lastNotified, lastSlot)
                }
                val scheduled = mutableSetOf<Int>()
                slots.forEach { reminder ->
                    val slot = reminder.minutesOfDay
                    val trigger = if (slot == catchUpSlot) {
                        now + CATCH_UP_DELAY_MS
                    } else if (isCalendar) {
                        EntryReminderPolicy.nextTriggerMillis(
                            entry,
                            ledger.checks,
                            today,
                            now,
                            slot,
                            reminder.weekdays,
                            ledger.skips,
                        )
                    } else {
                        EntryReminderPolicy.nextTriggerMillisQuick(recordedToday, today, now, slot, reminder.weekdays)
                    }
                    if (trigger == null) return@forEach
                    setAlarm(app, entry.id, slot, trigger)
                    scheduled += slot
                    LunoLog.i(
                        LOG_TAG,
                        "entry reminder scheduled: entry=${entry.id} slot=$slot trigger=$trigger " +
                            "catchUp=${slot == catchUpSlot} (${java.time.Instant.ofEpochMilli(trigger)})",
                    )
                }
                prefs.edit(commit = true) {
                    putStringSet(scheduledKey(entry.id), scheduled.map { it.toString() }.toSet())
                }
            }
            if (anyReminder) {
                setExpiryAlarm(app)
            } else {
                cancelExpiryAlarm(app)
            }
            prefs.edit(commit = true) { putStringSet(KEY_KNOWN_IDS, currentIds) }
        }
    }

    /** 记录某记录项某天某槽已弹过通知（接收器真正展示后调用）。 */
    fun markNotified(context: Context, entryId: String, day: Long, slot: Int) {
        val committed = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            // 用 commit：接收器紧接着可能结束进程，apply 的异步落盘会丢。
            .edit(commit = true) {
                putLong(lastNotifiedKey(entryId), day)
                putInt(lastNotifiedSlotKey(entryId), slot)
            }
        LunoLog.i(LOG_TAG, "entry reminder notified: entry=$entryId day=$day slot=$slot persisted=$committed")
    }

    /** 上次真正弹过通知的 (epochDay, 槽位)；没有记录返回 (MIN, MIN)。 */
    fun lastNotified(context: Context, entryId: String): Pair<Long, Int> {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(lastNotifiedKey(entryId), Long.MIN_VALUE) to
            prefs.getInt(lastNotifiedSlotKey(entryId), Int.MIN_VALUE)
    }

    /** 上次参与调度的记录项 id（接收器跨日收起通知用）。 */
    fun knownEntryIds(context: Context): Set<String> = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getStringSet(KEY_KNOWN_IDS, emptySet())
        .orEmpty()

    private fun lastNotifiedKey(entryId: String): String = KEY_LAST_NOTIFIED_PREFIX + entryId

    private fun lastNotifiedSlotKey(entryId: String): String = KEY_LAST_NOTIFIED_SLOT_PREFIX + entryId

    private fun scheduledKey(entryId: String): String = KEY_SCHEDULED_SLOTS_PREFIX + entryId

    private fun scheduledSlots(prefs: SharedPreferences, entryId: String): Set<Int> = prefs.getStringSet(scheduledKey(entryId), emptySet())
        .orEmpty()
        .mapNotNull { it.toIntOrNull() }
        .toSet()

    private fun setAlarm(context: Context, entryId: String, slot: Int, triggerMillis: Long) {
        ReminderAlarms.set(context, triggerMillis, reminderPendingIntent(context, entryId, slot), "entry reminder")
    }

    private fun cancelAlarm(context: Context, entryId: String, slot: Int) {
        ReminderAlarms.cancel(context, reminderPendingIntent(context, entryId, slot))
    }

    /** 「推迟」到点重弹：独立闹钟，不动每日调度。 */
    fun scheduleSnooze(context: Context, entryId: String, minutes: Int, slot: Int) {
        val safeMinutes = minutes.coerceIn(1, EntryMaxSnoozeMinutes)
        val trigger = System.currentTimeMillis() + safeMinutes.toLong() * 60_000L
        ReminderAlarms.set(context, trigger, snoozePendingIntent(context, entryId, slot), "entry snooze")
        LunoLog.i(LOG_TAG, "entry snooze scheduled: entry=$entryId minutes=$safeMinutes slot=$slot")
    }

    fun cancelSnooze(context: Context, entryId: String) {
        // 同一记录项同一时刻只有一个在途的推迟闹钟：请求码只按 entryId 区分，槽位放在 extra 里。
        ReminderAlarms.cancel(context, snoozePendingIntent(context, entryId, slot = 0))
    }

    private fun snoozePendingIntent(context: Context, entryId: String, slot: Int): PendingIntent = ReminderAlarms.broadcast(
        context = context,
        receiver = HabitReminderReceiver::class.java,
        requestCode = SNOOZE_REQUEST_MAGIC xor entryId.hashCode(),
    ) {
        action = ACTION_SNOOZE_FIRE
        putExtra(EXTRA_ENTRY_ID, entryId)
        putExtra(EXTRA_SLOT, slot)
    }

    /** 下一个本地 0 点：通知只活到当天，跨日统一收起。 */
    private fun setExpiryAlarm(context: Context) {
        val trigger = LocalDate.now().plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        ReminderAlarms.set(context, trigger, expiryPendingIntent(context), "entry reminder expiry")
    }

    private fun cancelExpiryAlarm(context: Context) {
        ReminderAlarms.cancel(context, expiryPendingIntent(context))
    }

    private fun expiryPendingIntent(context: Context): PendingIntent = ReminderAlarms.broadcast(
        context = context,
        receiver = HabitReminderReceiver::class.java,
        requestCode = EXPIRY_REQUEST_CODE,
    ) {
        action = ACTION_EXPIRE
    }

    private fun reminderPendingIntent(context: Context, entryId: String, slot: Int): PendingIntent = ReminderAlarms.broadcast(
        context = context,
        receiver = HabitReminderReceiver::class.java,
        requestCode = requestCode(entryId, slot),
    ) {
        action = ACTION_REMINDER
        putExtra(EXTRA_ENTRY_ID, entryId)
        putExtra(EXTRA_SLOT, slot)
    }

    /** 同一记录项的每个提醒槽一个请求码；跨记录项 / 跨槽靠 hash 区分。 */
    fun requestCode(entryId: String, slot: Int): Int = REQUEST_MAGIC xor (entryId + ":" + slot).hashCode()

    /** 通知 id（与闹钟请求码分离，规避旧版本遗留的 snooze）。 */
    fun notificationId(entryId: String): Int = NOTIFICATION_MAGIC xor entryId.hashCode()
}
