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
import hunoia.luno.records.reminder.habit.HabitReminderNotifier.toReminderTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 习惯提醒接收器（主进程，AlarmManager 触发 / 通知「+1」按钮）。
 *
 * - ACTION_REMINDER：到点。`goAsync` + 协程读配置；应打卡（DUE）、逾期（OVERDUE，仍可补打）
 *   与尚未开始（INACTIVE，从未打卡）才弹通知；已完成 / 跳过不弹；
 *   随后 [HabitReminderScheduler.rescheduleAll] 滚动到下一个应打卡日。
 * - ACTION_EXPIRE：每天 0 点收起昨天仍在屏的提醒，再按新的一天重排。
 * - ACTION_MARK_DONE：通知「+1」→ [EntryCenter.addEvent] 加一次；达标才收起通知。
 * - ACTION_SNOOZE：「推迟 N 分钟」→ 收起当前提醒并挂一个一次性闹钟（不动每日调度）。
 * - ACTION_SNOOZE_FIRE：推迟到点 → 重算状态，已完成 / 休整日 / 更晚的提醒槽已弹过则不再弹。
 */
class HabitReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            HabitReminderScheduler.ACTION_REMINDER -> {
                val habitId = intent.getStringExtra(HabitReminderScheduler.EXTRA_HABIT_ID) ?: return
                onReminder(app, habitId, intent)
            }

            HabitReminderScheduler.ACTION_MARK_DONE -> {
                val habitId = intent.getStringExtra(HabitReminderScheduler.EXTRA_HABIT_ID) ?: return
                onMarkDone(app, habitId, intent)
            }

            HabitReminderScheduler.ACTION_SNOOZE -> {
                val habitId = intent.getStringExtra(HabitReminderScheduler.EXTRA_HABIT_ID) ?: return
                onSnooze(app, habitId, intent)
            }

            HabitReminderScheduler.ACTION_SNOOZE_FIRE -> {
                val habitId = intent.getStringExtra(HabitReminderScheduler.EXTRA_HABIT_ID) ?: return
                onSnoozeFire(app, habitId, intent)
            }

            HabitReminderScheduler.ACTION_EXPIRE -> onExpire(app)

            else -> Unit
        }
    }

    private fun onReminder(context: Context, habitId: String, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = EntryCenter.getConfig()
                val entry = config.entryById(habitId)
                if (entry == null || entry.reminderTimes.isEmpty()) return@launch
                val today = LocalDate.now().toEpochDay()
                val slot = intent.getIntExtra(HabitReminderScheduler.EXTRA_SLOT, -1)
                    .takeIf { it >= 0 }
                    ?: entry.reminderTimes.lastOrNull()?.minutesOfDay
                    ?: 0
                if (!entry.hasCalendarSemantics) {
                    val recorded = config.eventsOfDay(entry.id, today).any {
                        it.text != null || it.value != null || it.values.isNotEmpty()
                    }
                    LunoLog.i(LOG_TAG, "entry quick reminder fire: entry=${entry.id} recorded=$recorded today=$today slot=$slot")
                    if (!recorded) {
                        HabitReminderNotifier.show(
                            context,
                            entry.toReminderTarget(),
                            today,
                            status = null,
                            slotMinutes = slot,
                        )
                        HabitReminderScheduler.markNotified(context, habitId, today, slot)
                    }
                    HabitReminderScheduler.rescheduleAll(context, config)
                    return@launch
                }
                val ledger = config.dayLedger(entry)
                val checks = ledger.checks
                val state = habitDayState(checks, today, entry.interval, today)
                LunoLog.i(LOG_TAG, "habit reminder fire: entry=${entry.id} state=$state today=$today slot=$slot")
                // INACTIVE = 从未打卡：与调度口径一致，从今天起每日提醒，直到首次打卡进入周期。
                if (state != HabitDayState.CHECKED && state != HabitDayState.SKIPPED) {
                    val target = if (entry.target == hunoia.luno.config.model.records.EntryTarget.TARGET) {
                        entry.safeDailyTarget.toInt().coerceAtLeast(1)
                    } else {
                        1
                    }
                    HabitReminderNotifier.show(
                        context,
                        entry.toReminderTarget(),
                        today,
                        HabitReminderStatus(
                            state = state,
                            streakDays = config.currentStreakOf(entry, today),
                            count = ledger.countOf(today, target),
                            target = target,
                        ),
                        slotMinutes = slot,
                    )
                    HabitReminderScheduler.markNotified(context, habitId, today, slot)
                }
                // 无论是否 DUE 都滚动到下一次（当天已完成 / 时间已过则顺延到下个应打卡日）。
                HabitReminderScheduler.rescheduleAll(context, config)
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
        if (HabitReminderNotifier.isTestHabit(habitId)) {
            // 进度测试：在内存里 +1 并重投，直到达标再收掉，能完整验进度组件与自动移除链路。
            if (HabitReminderNotifier.isProgressTestHabit(habitId)) {
                val count = HabitReminderNotifier.nextTestProgressCount()
                if (count >= HabitReminderNotifier.TEST_PROGRESS_TARGET) {
                    HabitReminderNotifier.cancel(context, habitId)
                } else {
                    CoroutineScope(Dispatchers.IO).launch {
                        HabitReminderNotifier.showTest(context, progress = true, count = count)
                        // 同样走真实链路：点一次后到时自动移除，测试通知也能验这个行为。
                        ProgressNotificationDismisser.scheduleFromSettings(
                            context,
                            HabitReminderScheduler.notificationId(habitId),
                            NotificationKind.REMINDER,
                        )
                    }
                }
            } else {
                HabitReminderNotifier.cancel(context, habitId)
            }
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 补卡目标日：通知触发当天；迟几天点「+1」仍补回正确的一天。
                val day = intent.getLongExtra(HabitReminderScheduler.EXTRA_DAY, -1L)
                    .takeIf { it >= 0 } ?: LocalDate.now().toEpochDay()
                val entry = EntryCenter.getConfig().entryById(habitId)
                if (entry != null && !entry.hasCalendarSemantics) return@launch
                if (entry != null && entry.hasCalendarSemantics) {
                    val step = if (entry.form == hunoia.luno.config.model.records.EntryForm.STEP) entry.primaryStep else 1.0
                    EntryCenter.addEvent(
                        hunoia.luno.config.model.records.EntryEvent.of(
                            habitId,
                            System.currentTimeMillis(),
                            value = step,
                            day = day,
                        ),
                    )
                }
                val after = EntryCenter.getConfig()
                val done = after.entryById(habitId)
                val ledger = done?.let { after.dayLedger(it) }
                val target = done?.let {
                    if (it.target == hunoia.luno.config.model.records.EntryTarget.TARGET) it.safeDailyTarget.toInt().coerceAtLeast(1) else 1
                } ?: 1
                val completed = done == null || ledger == null || day in ledger.checks
                if (completed) {
                    HabitReminderNotifier.cancel(context, habitId)
                    // 达标后不该再被推迟闹钟唤回。
                    HabitReminderScheduler.cancelSnooze(context, habitId)
                } else {
                    // 多次习惯还差几次：保留通知并静默刷新进度，用户可继续点「+1」。
                    val checks = ledger?.checks.orEmpty()
                    val today = LocalDate.now().toEpochDay()
                    val state = habitDayState(checks, day, done.interval, today)
                    val slot = intent.getIntExtra(HabitReminderScheduler.EXTRA_SLOT, 0).coerceAtLeast(0)
                    val count = ledger?.countOf(day, target) ?: 0
                    LunoLog.i(
                        LOG_TAG,
                        "habit reminder mark done: partial $count/$target",
                    )
                    // 只有「今天」的提醒才刷新正文；跨天补打不覆盖当天的提醒文案。
                    if (day == today) {
                        HabitReminderNotifier.refreshProgress(
                            context,
                            done.toReminderTarget(),
                            day,
                            HabitReminderStatus(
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
                            HabitReminderScheduler.notificationId(habitId),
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
        val minutes = intent.getIntExtra(HabitReminderScheduler.EXTRA_SNOOZE_MINUTES, 0)
            .takeIf { it > 0 }
            ?: EntryDefaultSnoozeMinutes
        val slot = intent.getIntExtra(HabitReminderScheduler.EXTRA_SLOT, 0).coerceAtLeast(0)
        LunoLog.i(LOG_TAG, "habit reminder snooze: habit=$habitId minutes=$minutes slot=$slot")
        HabitReminderNotifier.cancel(context, habitId)
        // 测试通知（假 id）：收起即可，不要挂一个指向不存在习惯的推迟闹钟。
        if (HabitReminderNotifier.isTestHabit(habitId)) {
            return
        }
        HabitReminderScheduler.scheduleSnooze(context, habitId, minutes, slot)
    }

    /** 推迟到点：状态已变（已完成 / 进入休整日）或更晚的提醒槽已弹过就静默收掉。 */
    private fun onSnoozeFire(context: Context, habitId: String, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = EntryCenter.getConfig()
                val habit = config.entryById(habitId)
                if (habit == null || habit.reminderTimes.isEmpty()) return@launch
                val today = LocalDate.now().toEpochDay()
                val slot = intent.getIntExtra(HabitReminderScheduler.EXTRA_SLOT, 0).coerceAtLeast(0)
                val (lastDay, lastSlot) = HabitReminderScheduler.lastNotified(context, habitId)
                if (!habit.hasCalendarSemantics) {
                    val recorded = config.eventsOfDay(habit.id, today).any {
                        it.text != null || it.value != null || it.values.isNotEmpty()
                    }
                    if (recorded) return@launch
                    if (lastDay == today && lastSlot > slot) return@launch
                    HabitReminderNotifier.show(
                        context,
                        habit.toReminderTarget(),
                        today,
                        status = null,
                        slotMinutes = slot,
                    )
                    HabitReminderScheduler.markNotified(context, habitId, today, slot)
                    return@launch
                }
                val ledger = config.dayLedger(habit)
                val checks = ledger.checks
                val state = habitDayState(checks, today, habit.interval, today)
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
                HabitReminderNotifier.show(
                    context,
                    habit.toReminderTarget(),
                    today,
                    HabitReminderStatus(
                        state = state,
                        streakDays = config.currentStreakOf(habit, today),
                        count = ledger.countOf(today, habit.safeDailyTarget.toInt().coerceAtLeast(1)),
                        target = habit.safeDailyTarget.toInt().coerceAtLeast(1),
                    ),
                    slotMinutes = slot,
                )
                HabitReminderScheduler.markNotified(context, habitId, today, slot)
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
                val ids = HabitReminderScheduler.knownHabitIds(context) +
                    config?.entries?.filter { it.reminderTimes.isNotEmpty() }?.map { it.id }.orEmpty()
                ids.forEach {
                    HabitReminderNotifier.cancel(context, it)
                    HabitReminderScheduler.cancelSnooze(context, it)
                }
                if (config != null) {
                    HabitReminderScheduler.rescheduleAll(context, config)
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
