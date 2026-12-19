package hunoia.luno.records.reminder.habit

import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.capability.notify.ProgressNotificationDismisser
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.recognition.referencedNotifyPresetIds
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryMaxSnoozeMinutes
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.hasCalendarSemantics
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.IslandCapability
import hunoia.luno.core.domain.IslandShareSpec
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.core.domain.NotificationProgressSpec
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.records.EntryExtras
import hunoia.luno.records.R

/**
 * 习惯提醒通知（三种呈现模式 + 回退链，模式语义见 `NotificationMode` / 通用通知设置）。
 *
 * 呈现机制（模式、岛细节、通道、图标、文案模板、回退链）全部由 `:capability:notify` 的
 * [LunoNotifier] 统一处理；本通知器只负责**习惯业务语义**：状态文案、动作（完成 / 推迟）、
 * 点击目标、强调色、进度。
 *
 * - 标准：HIGH 通道 heads-up + ongoing，点按进习惯编辑页。
 * - 实时：Android 16+ promotedOngoing（HyperOS 4 上系统渲染成岛）。
 * - 超级岛：`miui.focus.param` + XMSF 绕过；失败按门面的回退链降级。
 *
 * 调用方需在后台线程（岛发布含阻塞事务）。
 */
object HabitReminderNotifier {

    /** 模板可用的占位；设置页与运行时 key 共用这一份。 */
    val placeholders: List<NotificationPlaceholder> = listOf(
        NotificationPlaceholder("name", R.string.habit_placeholder_name),
        NotificationPlaceholder("count", R.string.habit_placeholder_count),
        NotificationPlaceholder("target", R.string.habit_placeholder_target),
        NotificationPlaceholder("streak", R.string.habit_placeholder_streak),
    )

    /** 测试通知用固定假 id：不写打卡、不参与调度，60 秒后自动收起。 */
    internal const val TEST_HABIT_ID = "__habit_reminder_test__"

    /** 进度测试通知的假 id：点 +1 只改内存计数（见 [nextTestProgressCount]）。 */
    internal const val TEST_PROGRESS_HABIT_ID = "__habit_reminder_test_progress__"

    /** 进度测试的目标次数：3 次既能看到「节点 = 次数」，也能连续点两下验到达标。 */
    internal const val TEST_PROGRESS_TARGET = 3
    private const val TEST_TIMEOUT_SECONDS = 60

    /** 进度测试的当前计数（进程内）：不落盘，重发测试时重置。 */
    @Volatile
    private var testProgressCount: Int = 1

    private val notifier: LunoNotifier by lazy { LunoNotifier.get(hunoia.luno.core.AppContext.get()) }

    /** 测试通知（假 habit id）——接收器据此跳过配置写入并只给轻反馈。 */

    /** 测试通知（假 id）：不写任何配置 / 事件，只给轻反馈。 */
    fun isTestHabit(habitId: String): Boolean = habitId == TEST_HABIT_ID || habitId == TEST_PROGRESS_HABIT_ID

    /**
     * 通知层的记录项视图：把统一记录项投影成通知器需要的字段（id / 名称 / 颜色 / 目标 / 推迟时长），
     * 不绑定具体存储域（旧习惯或新 Entry 事件都能用同一套提醒呈现）。
     */
    fun Entry.toReminderTarget(): EntryReminderTarget = EntryReminderTarget(
        id = id,
        name = name,
        color = color,
        target = if (target == hunoia.luno.config.model.records.EntryTarget.TARGET) {
            safeDailyTarget.toInt().coerceAtLeast(1)
        } else {
            1
        },
        snoozeMinutes = snoozeMinutes,
        quickOnly = !hasCalendarSemantics,
    )

    /** 进度测试通知：点「+1」只在内存里递增，不写配置（验进度组件 / 自动移除链路用）。 */
    fun isProgressTestHabit(habitId: String): Boolean = habitId == TEST_PROGRESS_HABIT_ID

    /** 进度测试的下一次计数（1-based）：到 [TEST_PROGRESS_TARGET] 即达标。 */
    fun nextTestProgressCount(): Int {
        testProgressCount = (testProgressCount + 1).coerceAtMost(TEST_PROGRESS_TARGET)
        return testProgressCount
    }

    suspend fun show(
        context: Context,
        habit: EntryReminderTarget,
        day: Long,
        status: HabitReminderStatus?,
        slotMinutes: Int = 0,
    ) {
        post(context, habit, day, status, slotMinutes, test = false)
    }

    /**
     * 「发送测试通知」：立即发一条，60 秒后自动收起，不写任何打卡。
     *
     * [progress] = true 时发「进度测试通知」：假习惯目标 3 次、当前 [count] 次，
     * 岛 / 通知栏都会带进度组件；点「+1」只改内存计数并重投（见 [nextTestProgressCount]）。
     */
    suspend fun showTest(
        context: Context,
        progress: Boolean = false,
        count: Int = 1,
        style: NotificationStyle? = null,
    ) {
        val app = context.applicationContext
        if (progress) {
            testProgressCount = count.coerceIn(1, TEST_PROGRESS_TARGET)
        }
        val habit = Entry(
            id = if (progress) TEST_PROGRESS_HABIT_ID else TEST_HABIT_ID,
            name = app.getString(R.string.habit_reminder_test_name),
            dailyTarget = if (progress) TEST_PROGRESS_TARGET.toDouble() else 1.0,
            target = if (progress) hunoia.luno.config.model.records.EntryTarget.TARGET else hunoia.luno.config.model.records.EntryTarget.DONE,
        )
        val day = java.time.LocalDate.now().toEpochDay()
        val status = if (progress) {
            HabitReminderStatus(
                state = HabitDayState.DUE,
                streakDays = 0,
                count = testProgressCount,
                target = TEST_PROGRESS_TARGET,
            )
        } else {
            null
        }
        post(context, habit.toReminderTarget(), day, status = status, slotMinutes = 0, test = true, style = style)
    }

    /**
     * 焦点鉴权预热：配置里真的会用到岛（全局 / 类型 / 识别规则预设）且能力 READY 时才跑一次。
     * 应用启动时调用；无配置 / 无能力时零开销返回。
     */
    suspend fun warmupIsland(context: Context) {
        val app = context.applicationContext
        val display = runCatching { ConfigProvider.getAdvancedSettings().notificationDisplay }
            .getOrElse { return }
        val rulePresetIds = runCatching {
            ConfigProvider.getActionSettings().recognition.referencedNotifyPresetIds()
        }.getOrDefault(emptySet())
        if (!display.usesIsland(rulePresetIds)) return
        if (notifier.probeIslandCapability() != IslandCapability.READY) return
        notifier.ensureChannel(NotificationKind.REMINDER)
        notifier.warmupIsland(notifier.channelId(NotificationKind.REMINDER))
        // 进程被杀可能让聚合摘要与活动通知错位：启动时重算一次（幂等）。
        notifier.resyncGroups()
    }

    /**
     * 「+1」后未达标：静默刷新进度（不响铃 / 震动），岛与通知栏都要更新。
     *
     * 岛模式下**必须重投**：不重投就只剩 SystemUI 按 `clickWithCollapse` 收岛，用户看不到
     * 进度变化。重投用短展开把新进度闪一下，到时由系统自动收回胶囊。
     */
    suspend fun refreshProgress(
        context: Context,
        habit: EntryReminderTarget,
        day: Long,
        status: HabitReminderStatus?,
        slotMinutes: Int,
    ) {
        val app = context.applicationContext
        val notificationId = HabitReminderScheduler.notificationId(habit.id)
        if (!notifier.isActive(notificationId)) return
        post(
            app,
            habit,
            day,
            status,
            slotMinutes,
            test = false,
            silent = true,
            autoExpandOverride = true,
            expandedSecondsOverride = PROGRESS_CONFIRM_SECONDS,
        )
    }

    private suspend fun post(
        context: Context,
        habit: EntryReminderTarget,
        day: Long,
        status: HabitReminderStatus?,
        slotMinutes: Int,
        test: Boolean,
        silent: Boolean = false,
        autoExpandOverride: Boolean? = null,
        expandedSecondsOverride: Int? = null,
        style: NotificationStyle? = null,
    ) {
        val app = context.applicationContext
        val notificationId = HabitReminderScheduler.notificationId(habit.id)
        // 新一轮提醒覆盖旧条目：先撤掉上一次「点击后自动移除」的计时，
        // 否则旧计时到点会把刚发的新提醒误删。
        ProgressNotificationDismisser.cancel(app, notificationId)
        LunoLog.i(LOG_TAG, "habit reminder show: habit=${habit.id} day=$day slot=$slotMinutes test=$test id=$notificationId")

        val name = habit.name.ifBlank { app.getString(R.string.habit_reminder_title) }
        val body = when {
            test && status == null -> app.getString(R.string.habit_reminder_test_body)
            habit.quickOnly -> app.getString(R.string.entry_reminder_quick_body, name)
            else -> statusText(app, status)
        }
        val target = status?.target ?: habit.target
        val count = status?.count ?: 0
        val spec =
            NotificationSpec(
                kind = NotificationKind.REMINDER,
                notificationId = notificationId,
                content = NotificationContent(
                    title = if (test) app.getString(R.string.habit_reminder_test_title) else name,
                    text = body,
                    capsuleText = capsuleText(app, habit, status),
                    placeholders = mapOf(
                        "name" to name,
                        "count" to count.coerceIn(0, target.coerceAtLeast(1)).toString(),
                        "target" to target.coerceAtLeast(1).toString(),
                        "streak" to (status?.streakDays ?: 0).toString(),
                    ),
                ),
                ongoing = true,
                accentColor = habit.color,
                autoCancel = test,
                timeoutSeconds = if (test) TEST_TIMEOUT_SECONDS else null,
                autoExpandOverride = autoExpandOverride,
                expandedSecondsOverride = expandedSecondsOverride,
                contentIntentUri = detailIntentUri(app, habit.id, test, openRecord = habit.quickOnly),
                share = IslandShareSpec(
                    title = name,
                    content = body,
                    shareContent = app.getString(R.string.habit_reminder_share_content, name, body),
                ),
                actions = if (habit.quickOnly) emptyList() else buildActions(app, habit, day, slotMinutes, test),
                progress = if (!habit.quickOnly && target > 1) {
                    NotificationProgressSpec(count = count, target = target, color = habit.color)
                } else {
                    null
                },
                silent = silent,
                style = style,
            )
        val result = notifier.post(spec)
        LunoLog.i(LOG_TAG, "habit reminder posted: id=$notificationId result=$result test=$test")
    }

    private fun buildActions(
        app: Context,
        habit: EntryReminderTarget,
        day: Long,
        slotMinutes: Int,
        test: Boolean,
    ): List<NotificationActionSpec> = buildList {
        actionIntentUri(app, habit.id, day, slotMinutes, HabitReminderScheduler.ACTION_MARK_DONE)?.let {
            add(
                NotificationActionSpec(
                    key = ACTION_KEY_DONE,
                    title = doneLabel(app, habit),
                    target = NotificationActionTarget.Broadcast(it),
                    // 点了不立刻收岛：先重投新进度，看到变化后再由系统收回胶囊。
                    // 预设槽位显式设置收起行为时以预设为准。
                    collapseOnClick = false,
                ),
            )
        }
        // 普通测试通知只有一个按钮（就是「点击链路能不能走通」的探针）；
        // 进度测试通知带两个，用来验「进度 + 多动作」的真实布局。
        if (!test || isProgressTestHabit(habit.id)) {
            snoozeActionUri(app, habit, day, slotMinutes)?.let {
                add(
                    NotificationActionSpec(
                        key = ACTION_KEY_SNOOZE,
                        title = snoozeLabel(app, habit),
                        target = NotificationActionTarget.Broadcast(it),
                    ),
                )
            }
        }
    }

    /** 胶囊摘要：多次习惯带上进度（`2/5 喝水`）；长度截断由门面按设置统一处理。 */
    private fun capsuleText(app: Context, habit: EntryReminderTarget, status: HabitReminderStatus?): String {
        val name = habit.name.ifBlank { app.getString(R.string.habit_reminder_capsule) }
        if (habit.quickOnly) return name
        val target = status?.target ?: 1
        return if (status != null && target > 1) {
            "${status.count.coerceIn(0, target)}/$target $name"
        } else {
            name
        }
    }

    /** 动作文案：单次习惯点下去就是完成，多次习惯才是「+1」。 */
    private fun doneLabel(app: Context, habit: EntryReminderTarget): String = app.getString(
        if (habit.target > 1) R.string.habit_reminder_done else R.string.habit_reminder_complete,
    )

    /** 展开态正文：状态 + 连续天数；多次习惯显示今日进度。 */
    private fun statusText(app: Context, status: HabitReminderStatus?): String {
        if (status == null) return app.getString(R.string.habit_reminder_status_plain)
        val target = status.target.coerceAtLeast(1)
        if (target > 1) {
            val done = status.count.coerceIn(0, target)
            // 通知 / 岛卡片都是单行排版：只给「今日 x/y」，不拼连续天数（会换行）。
            return app.getString(R.string.habit_reminder_status_progress_short, done, target)
        }
        return when (status.state) {
            HabitDayState.CHECKED,
            HabitDayState.SKIPPED,
            -> app.getString(R.string.habit_reminder_status_plain)

            HabitDayState.INACTIVE -> app.getString(R.string.habit_reminder_status_inactive)

            HabitDayState.OVERDUE ->
                app.getString(R.string.habit_reminder_status_overdue, status.streakDays)

            HabitDayState.DUE ->
                app.getString(R.string.habit_reminder_status_due, status.streakDays)
        }
    }

    private fun detailIntentUri(app: Context, habitId: String, test: Boolean, openRecord: Boolean = false): String? {
        val intent = if (test) {
            Intent().setClassName(app, "hunoia.luno.ui.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            EntryExtras.detailIntent(app, habitId, openRecord = openRecord)
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    private fun actionIntentUri(
        app: Context,
        habitId: String,
        day: Long,
        slotMinutes: Int,
        action: String,
    ): String? {
        val intent = Intent(app, HabitReminderReceiver::class.java).apply {
            this.action = action
            putExtra(HabitReminderScheduler.EXTRA_HABIT_ID, habitId)
            putExtra(HabitReminderScheduler.EXTRA_DAY, day)
            putExtra(HabitReminderScheduler.EXTRA_SLOT, slotMinutes)
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    /** 「推迟 N 分钟」按钮文案（N 来自习惯设置，支持到 6 小时）。 */
    private fun snoozeLabel(app: Context, habit: EntryReminderTarget): String = formatSnoozeDuration(app, habit.snoozeMinutes)

    private fun formatSnoozeDuration(app: Context, minutes: Int): String {
        val safe = minutes.coerceIn(1, EntryMaxSnoozeMinutes)
        val hours = safe / 60
        val rest = safe % 60
        return when {
            hours == 0 -> app.getString(R.string.habit_reminder_snooze_minutes, rest)
            rest == 0 -> app.getString(R.string.habit_reminder_snooze_hours, hours)
            else -> app.getString(R.string.habit_reminder_snooze_hours_minutes, hours, rest)
        }
    }

    private fun snoozeActionUri(app: Context, habit: EntryReminderTarget, day: Long, slotMinutes: Int): String? {
        val intent = Intent(app, HabitReminderReceiver::class.java).apply {
            action = HabitReminderScheduler.ACTION_SNOOZE
            putExtra(HabitReminderScheduler.EXTRA_HABIT_ID, habit.id)
            putExtra(HabitReminderScheduler.EXTRA_DAY, day)
            putExtra(HabitReminderScheduler.EXTRA_SLOT, slotMinutes)
            putExtra(
                HabitReminderScheduler.EXTRA_SNOOZE_MINUTES,
                habit.snoozeMinutes.coerceIn(1, EntryMaxSnoozeMinutes),
            )
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    /** 当前是否已有该习惯的提醒在通知栏（避免配置流重排时重复补弹 / 覆盖在屏通知）。 */
    fun isShowing(context: Context, habitId: String): Boolean = notifier.isActive(HabitReminderScheduler.notificationId(habitId))

    /** 收起通知（「完成」「跳过今天」、当天 0 点或删除 / 关闭习惯时）。 */
    fun cancel(context: Context, habitId: String) {
        val notificationId = HabitReminderScheduler.notificationId(habitId)
        // 通知要被撤掉了，对应的自动移除计时也没意义（否则会对着同一个 id 再 cancel 一次）。
        ProgressNotificationDismisser.cancel(context, notificationId)
        notifier.cancel(notificationId)
    }

    private const val ACTION_KEY_DONE = "habit_done"
    private const val ACTION_KEY_SNOOZE = "habit_snooze"

    /** 「+1」进度重投时大岛停留秒数：够看清进度变化，又不让岛赖着不走。 */
    private const val PROGRESS_CONFIRM_SECONDS = 2

    /** 提醒层最小的记录项形状（[Entry] 映射到这里）。 */
    data class EntryReminderTarget(
        val id: String,
        val name: String,
        val color: Int,
        val target: Int,
        val snoozeMinutes: Int,
        /** 记数 / 随记等只记录型：只提醒「今天还没记录」，不带 +1 / 推迟动作。 */
        val quickOnly: Boolean = false,
    )
}

/** 一条提醒所需的习惯状态快照（接收器从配置派生，通知器只负责排版）。 */
data class HabitReminderStatus(
    val state: HabitDayState,
    val streakDays: Long,
    /** 当天已完成次数；单次习惯 = 0 / 1。 */
    val count: Int = 0,
    /** 当天目标次数；1 表示单次习惯。 */
    val target: Int = 1,
)
