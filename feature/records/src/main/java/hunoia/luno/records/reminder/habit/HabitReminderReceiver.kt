package hunoia.luno.records.reminder.habit

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import hunoia.luno.capability.notify.ProgressNotificationDismisser
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.records.EntryDefaultSnoozeMinutes
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.currentStreakOf
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.habitDayState
import hunoia.luno.config.model.records.hasCalendarSemantics
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.reminder.entry.EntryReminderNotifier
import hunoia.luno.records.reminder.entry.EntryReminderNotifier.toReminderTarget
import hunoia.luno.records.reminder.entry.EntryReminderScheduler
import hunoia.luno.records.reminder.entry.EntryReminderStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 记录项提醒接收器（主进程，AlarmManager 触发 / 通知按钮）。
 *
 * 类名与包名保持历史身份：已装机版本挂出的 AlarmManager PendingIntent 与通知广播指向
 * 这个 FQN，改类名会让旧闹钟失效；内部已全部委托给 `reminder.entry` 的
 * [EntryReminderScheduler] / [EntryReminderNotifier]（与 Todo 提醒共用调度骨架）。
 *
 * - ACTION_REMINDER：到点。`goAsync` + 协程读配置；应打卡（DUE）、逾期（OVERDUE，仍可补打）
 *   与尚未开始（INACTIVE，从未打卡）才弹通知；已完成 / 跳过不弹；
 *   随后 [EntryReminderScheduler.rescheduleAll] 滚动到下一个应打卡日。
 * - ACTION_EXPIRE：每天 0 点收起昨天仍在屏的提醒，再按新的一天重排。
 * - ACTION_MARK_DONE：通知「+1」→ [EntryCenter.addEvent] 加一次；达标才收起通知。
 * - ACTION_SNOOZE：「推迟 N 分钟」→ 收起当前提醒并挂一个一次性闹钟（不动每日调度）。
 * - ACTION_SNOOZE_FIRE：推迟到点 → 重算状态，已完成 / 休整日 / 更晚的提醒槽已弹过则不再弹。
 */
class HabitReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            EntryReminderScheduler.ACTION_REMINDER -> {
                val habitId = intent.getStringExtra(EntryReminderScheduler.EXTRA_ENTRY_ID) ?: return
                onReminder(app, habitId, intent)
            }

            EntryReminderScheduler.ACTION_MARK_DONE -> {
                val habitId = intent.getStringExtra(EntryReminderScheduler.EXTRA_ENTRY_ID) ?: return
                onMarkDone(app, habitId, intent)
            }

            EntryReminderScheduler.ACTION_SNOOZE -> {
                val habitId = intent.getStringExtra(EntryReminderScheduler.EXTRA_ENTRY_ID) ?: return
                onSnooze(app, habitId, intent)
            }

            EntryReminderScheduler.ACTION_SNOOZE_FIRE -> {
                val habitId = intent.getStringExtra(EntryReminderScheduler.EXTRA_ENTRY_ID) ?: return
                onSnoozeFire(app, habitId, intent)
            }

            EntryReminderScheduler.ACTION_EXPIRE -> onExpire(app)

            else -> Unit
        }
    }

    private fun onReminder(context: Context, habitId: String, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = EntryCenter.getConfig()
                val entry = config.entryById(habitId)
                if (entry == null || entry.archived || entry.reminderTimes.isEmpty()) return@launch
                val today = LocalDate.now().toEpochDay()
                val slot = intent.getIntExtra(EntryReminderScheduler.EXTRA_SLOT, -1)
                    .takeIf { it >= 0 }
                    ?: entry.reminderTimes.lastOrNull()?.minutesOfDay
                    ?: 0
                if (!entry.hasCalendarSemantics) {
                    val recorded = config.eventsOfDay(entry.id, today).any {
                        it.text != null || it.value != null || it.values.isNotEmpty()
                    }
                    LunoLog.i(LOG_TAG, "entry quick reminder fire: entry=${entry.id} recorded=$recorded today=$today slot=$slot")
                    if (!recorded) {
                        EntryReminderNotifier.show(
                            context,
                            entry.toReminderTarget(),
                            today,
                            status = null,
                            slotMinutes = slot,
                        )
                        EntryReminderScheduler.markNotified(context, habitId, today, slot)
                    }
                    EntryReminderScheduler.rescheduleAll(context, config)
                    return@launch
                }
                val ledger = config.dayLedger(entry)
                val checks = ledger.checks
                val state = habitDayState(
                    checks,
                    today,
                    entry.interval,
                    today,
                    entry.frequencyKind,
                    entry.timesPerWeek,
                    entry.weekdays,
                    ledger.skips,
                )
                LunoLog.i(LOG_TAG, "habit reminder fire: entry=${entry.id} state=$state today=$today slot=$slot")
                // INACTIVE = 从未打卡：与调度口径一致，从今天起每日提醒，直到首次打卡进入周期。
                if (state != HabitDayState.CHECKED && state != HabitDayState.SKIPPED) {
                    val target = if (entry.target == hunoia.luno.config.model.records.EntryTarget.TARGET) {
                        entry.safeDailyTarget
                    } else {
                        1.0
                    }
                    EntryReminderNotifier.show(
                        context,
                        entry.toReminderTarget(),
                        today,
                        EntryReminderStatus(
                            state = state,
                            streakDays = config.currentStreakOf(entry, today),
                            count = ledger.countOf(today, target),
                            target = target,
                        ),
                        slotMinutes = slot,
                    )
                    EntryReminderScheduler.markNotified(context, habitId, today, slot)
                }
                // 无论是否 DUE 都滚动到下一次（当天已完成 / 时间已过则顺延到下个应打卡日）。
                EntryReminderScheduler.rescheduleAll(context, config)
            } catch (e: Exception) {
                LunoLog.w(LOG_TAG, "habit reminder fire failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    private fun onMarkDone(context: Context, habitId: String, intent: Intent) {
        LunoLog.i(LOG_TAG, "habit reminder mark done: habit=$habitId")
        // 一次点击只记一次：岛按钮在部分 ROM 上会重复投递广播（连点 / 系统重放），
        // 没有这层保护时连点几下就把多次习惯直接点达标（「点 +1 直接完成了」）。
        // 测试通知也走合并窗口，否则验不了「连点只算一次」。
        if (debounced(habitId)) return
        // 测试通知（假 id）：不写任何配置，只给一条轻反馈当「点击链路走通了」的信号。
        if (EntryReminderNotifier.isTestEntry(habitId)) {
            // 进度测试：在内存里 +1 并重投，直到达标再收掉，能完整验进度组件与自动移除链路。
            if (EntryReminderNotifier.isProgressTestEntry(habitId)) {
                val count = EntryReminderNotifier.nextTestProgressCount()
                if (count >= EntryReminderNotifier.TEST_PROGRESS_TARGET) {
                    EntryReminderNotifier.cancel(context, habitId)
                } else {
                    CoroutineScope(Dispatchers.IO).launch {
                        EntryReminderNotifier.showTest(context, progress = true, count = count)
                        // 同样走真实链路：点一次后到时自动移除，测试通知也能验这个行为。
                        ProgressNotificationDismisser.scheduleFromSettings(
                            context,
                            EntryReminderScheduler.notificationId(habitId),
                            NotificationKind.REMINDER,
                        )
                    }
                }
            } else {
                EntryReminderNotifier.cancel(context, habitId)
            }
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 补卡目标日：通知触发当天；迟几天点「+1」仍补回正确的一天。
                val day = intent.getLongExtra(EntryReminderScheduler.EXTRA_DAY, -1L)
                    .takeIf { it >= 0 } ?: LocalDate.now().toEpochDay()
                val entry = EntryCenter.entryById(habitId)
                if (entry?.archived == true) {
                    EntryReminderNotifier.cancel(context, habitId)
                    return@launch
                }
                // 记一笔按记录项自己决定写什么（打卡 +1 / 步进 +一步）；不能自动写的走不到这里。
                if (entry != null) {
                    EntryCenter.record(habitId, day = day)
                }
                val after = EntryCenter.getConfig()
                val done = after.entryById(habitId)
                val ledger = done?.let { after.dayLedger(it) }
                val target = done?.let {
                    if (it.target == hunoia.luno.config.model.records.EntryTarget.TARGET) it.safeDailyTarget else 1.0
                } ?: 1.0
                val completed = done == null || ledger == null || day in ledger.checks
                if (completed) {
                    EntryReminderNotifier.cancel(context, habitId)
                    // 达标后不该再被推迟闹钟唤回。
                    EntryReminderScheduler.cancelSnooze(context, habitId)
                } else {
                    // 多次习惯还差几次：保留通知并静默刷新进度，用户可继续点「+1」。
                    val checks = ledger?.checks.orEmpty()
                    val today = LocalDate.now().toEpochDay()
                    val state = habitDayState(
                        checks,
                        day,
                        done.interval,
                        today,
                        done.frequencyKind,
                        done.timesPerWeek,
                        done.weekdays,
                        ledger?.skips.orEmpty(),
                    )
                    val slot = intent.getIntExtra(EntryReminderScheduler.EXTRA_SLOT, 0).coerceAtLeast(0)
                    val count = ledger?.countOf(day, target) ?: 0.0
                    LunoLog.i(
                        LOG_TAG,
                        "habit reminder mark done: partial $count/$target",
                    )
                    // 只有「今天」的提醒才刷新正文；跨天补打不覆盖当天的提醒文案。
                    if (day == today) {
                        EntryReminderNotifier.refreshProgress(
                            context,
                            done.toReminderTarget(),
                            day,
                            EntryReminderStatus(
                                state = state,
                                streakDays = after.currentStreakOf(done, today),
                                count = count,
                                target = target,
                            ),
                            slot,
                        )
                        // 进度类通知的「点击后到时移除」：通用通知设置里的时长，
                        // 期间再点一次会重置计时，达标走上面的 cancel。
                        ProgressNotificationDismisser.scheduleFromSettings(
                            context,
                            EntryReminderScheduler.notificationId(habitId),
                            NotificationKind.REMINDER,
                        )
                    }
                }
            } catch (e: Exception) {
                LunoLog.w(LOG_TAG, "habit reminder mark done failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    /** 「推迟 N 分钟」：收起当前提醒并挂一次性闹钟；每日调度不受影响。 */
    private fun onSnooze(context: Context, habitId: String, intent: Intent) {
        val minutes = intent.getIntExtra(EntryReminderScheduler.EXTRA_SNOOZE_MINUTES, 0)
            .takeIf { it > 0 }
            ?: EntryDefaultSnoozeMinutes
        val slot = intent.getIntExtra(EntryReminderScheduler.EXTRA_SLOT, 0).coerceAtLeast(0)
        LunoLog.i(LOG_TAG, "habit reminder snooze: habit=$habitId minutes=$minutes slot=$slot")
        EntryReminderNotifier.cancel(context, habitId)
        // 测试通知（假 id）：收起即可，不要挂一个指向不存在习惯的推迟闹钟。
        if (EntryReminderNotifier.isTestEntry(habitId)) {
            return
        }
        EntryReminderScheduler.scheduleSnooze(context, habitId, minutes, slot)
    }

    /** 推迟到点：状态已变（已完成 / 进入休整日）或更晚的提醒槽已弹过就静默收掉。 */
    private fun onSnoozeFire(context: Context, habitId: String, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = EntryCenter.getConfig()
                val habit = config.entryById(habitId)
                if (habit == null || habit.archived || habit.reminderTimes.isEmpty()) return@launch
                val today = LocalDate.now().toEpochDay()
                val slot = intent.getIntExtra(EntryReminderScheduler.EXTRA_SLOT, 0).coerceAtLeast(0)
                val (lastDay, lastSlot) = EntryReminderScheduler.lastNotified(context, habitId)
                if (!habit.hasCalendarSemantics) {
                    val recorded = config.eventsOfDay(habit.id, today).any {
                        it.text != null || it.value != null || it.values.isNotEmpty()
                    }
                    if (recorded) return@launch
                    if (lastDay == today && lastSlot > slot) return@launch
                    EntryReminderNotifier.show(
                        context,
                        habit.toReminderTarget(),
                        today,
                        status = null,
                        slotMinutes = slot,
                    )
                    EntryReminderScheduler.markNotified(context, habitId, today, slot)
                    return@launch
                }
                val ledger = config.dayLedger(habit)
                val checks = ledger.checks
                val state = habitDayState(
                    checks,
                    today,
                    habit.interval,
                    today,
                    habit.frequencyKind,
                    habit.timesPerWeek,
                    habit.weekdays,
                    ledger.skips,
                )
                if (state == HabitDayState.CHECKED || state == HabitDayState.SKIPPED) {
                    LunoLog.i(LOG_TAG, "habit snooze fire skipped: habit=$habitId state=$state")
                    return@launch
                }
                // 推迟期间更晚的提醒槽已经响过：不再重复弹，避免用户被同一习惯反复打扰。
                if (lastDay == today && lastSlot > slot) {
                    LunoLog.i(LOG_TAG, "habit snooze fire skipped: later slot=$lastSlot > $slot")
                    return@launch
                }
                LunoLog.i(LOG_TAG, "habit snooze fire: habit=$habitId state=$state slot=$slot")
                EntryReminderNotifier.show(
                    context,
                    habit.toReminderTarget(),
                    today,
                    EntryReminderStatus(
                        state = state,
                        streakDays = config.currentStreakOf(habit, today),
                        count = ledger.countOf(today, habit.safeDailyTarget),
                        target = habit.safeDailyTarget,
                    ),
                    slotMinutes = slot,
                )
                EntryReminderScheduler.markNotified(context, habitId, today, slot)
            } catch (e: Exception) {
                LunoLog.w(LOG_TAG, "habit snooze fire failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    /**
     * 「+1」合并窗口：同一习惯在 [INCREMENT_DEBOUNCE_MS] 内的重复广播只算一次。
     * 用 `elapsedRealtime`（不受系统时间调整影响）且在锁内「读 + 写」，避免并发双开。
     */
    private fun debounced(habitId: String): Boolean = synchronized(lastIncrementAt) {
        val now = SystemClock.elapsedRealtime()
        val last = lastIncrementAt[habitId]
        if (last != null && now - last < INCREMENT_DEBOUNCE_MS) {
            LunoLog.i(LOG_TAG, "habit reminder mark done debounced: habit=$habitId delta=${now - last}ms")
            true
        } else {
            lastIncrementAt[habitId] = now
            false
        }
    }

    private companion object {
        /** 一次物理点击只记一次的窗口；足够盖住连点与 ROM 的重复投递。 */
        const val INCREMENT_DEBOUNCE_MS = 600L

        /** 习惯 id → 上次计数时刻（elapsedRealtime）：仅进程内，进程重建后自然失效。 */
        val lastIncrementAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    }

    /** 跨日：收起昨天所有休息在屏的提醒，再按新的一天重排（含当天已过时间的补弹）。 */
    private fun onExpire(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = runCatching { EntryCenter.getConfig() }.getOrNull()
                val ids = EntryReminderScheduler.knownEntryIds(context) +
                    config?.entries?.filter { it.reminderTimes.isNotEmpty() }?.map { it.id }.orEmpty()
                ids.forEach {
                    EntryReminderNotifier.cancel(context, it)
                    EntryReminderScheduler.cancelSnooze(context, it)
                }
                if (config != null) {
                    EntryReminderScheduler.rescheduleAll(context, config)
                }
                LunoLog.i(LOG_TAG, "habit reminder expired: cancelled=${ids.size}")
            } catch (e: Exception) {
                LunoLog.w(LOG_TAG, "habit reminder expire failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
