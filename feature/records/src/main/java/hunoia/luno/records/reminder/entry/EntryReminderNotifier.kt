package hunoia.luno.records.reminder.entry

import android.content.Context
import android.content.Intent
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.recognition.referencedNotifyPresetIds
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryFrequencyKind
import hunoia.luno.config.model.records.EntryMaxSnoozeMinutes
import hunoia.luno.config.model.records.EntryRecordAction
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.formatEntryValue
import hunoia.luno.config.model.records.recordAction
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
import hunoia.luno.records.reminder.ReminderNotifications
import hunoia.luno.records.reminder.habit.HabitReminderReceiver
import hunoia.luno.ui.theme.resolveArgb

/**
 * 记录项（Entry）提醒通知（三种呈现模式 + 回退链，模式语义见 `NotificationMode` / 通用通知设置）。
 *
 * 呈现机制（模式、岛细节、通道、图标、文案模板、回退链）全部由 `:capability:notify` 的
 * LunoNotifier 统一处理，共用通知口见 [ReminderNotifications]；本通知器只负责**记录项业务语义**：
 * 状态文案、动作（完成 / 推迟）、点击目标、强调色、进度。
 *
 * - 标准：HIGH 通道 heads-up + ongoing，点按进记录项详情 / 快速输入。
 * - 实时：Android 16+ promotedOngoing（HyperOS 4 上系统渲染成岛）。
 * - 超级岛：`miui.focus.param` + XMSF 绕过；失败按门面的回退链降级。
 *
 * 调用方需在后台线程（岛发布含阻塞事务）。
 */
object EntryReminderNotifier {

    /** 模板可用的占位；设置页与运行时 key 共用这一份。 */
    val placeholders: List<NotificationPlaceholder> = listOf(
        NotificationPlaceholder("name", R.string.habit_placeholder_name),
        NotificationPlaceholder("count", R.string.habit_placeholder_count),
        NotificationPlaceholder("target", R.string.habit_placeholder_target),
        NotificationPlaceholder("streak", R.string.habit_placeholder_streak),
    )

    /** 测试通知用固定假 id：不写记录、不参与调度，60 秒后自动收起。 */
    internal const val TEST_ENTRY_ID = "__habit_reminder_test__"

    /** 进度测试通知的假 id：点 +1 只改内存计数（见 [nextTestProgressCount]）。 */
    internal const val TEST_PROGRESS_ENTRY_ID = "__habit_reminder_test_progress__"

    /** 进度测试的目标次数：3 次既能看到「节点 = 次数」，也能连续点两下验到达标。 */
    internal const val TEST_PROGRESS_TARGET = 3
    private const val TEST_TIMEOUT_SECONDS = 60

    /** 进度测试的当前计数（进程内）：不落盘，重发测试时重置。 */
    @Volatile
    private var testProgressCount: Int = 1

    /** 测试通知（假 id）——接收器据此跳过配置写入并只给轻反馈。 */
    fun isTestEntry(entryId: String): Boolean = entryId == TEST_ENTRY_ID || entryId == TEST_PROGRESS_ENTRY_ID

    /**
     * 通知层的记录项视图：把统一记录项投影成通知器需要的字段（id / 名称 / 颜色 / 目标 / 推迟时长），
     * 通知器不绑定存储域。
     */
    fun Entry.toReminderTarget(): EntryReminderTarget = EntryReminderTarget(
        id = id,
        name = name,
        colorSpec = colorSpec,
        target = if (target == EntryTarget.TARGET) safeDailyTarget else 1.0,
        snoozeMinutes = snoozeMinutes,
        decimals = decimals,
        unit = unit,
        integerOnly = isCountTarget,
        // 只有能自动写值的记录项才给「+1」动作；直接录入的计数项与随记只能打开录入弹层。
        quickOnly = recordAction == EntryRecordAction.OpenRecord,
        weeklyStreak = frequencyKind == EntryFrequencyKind.WEEKLY,
    )

    /** 进度测试通知：点「+1」只在内存里递增，不写配置（验进度组件 / 自动移除链路用）。 */
    fun isProgressTestEntry(entryId: String): Boolean = entryId == TEST_PROGRESS_ENTRY_ID

    /** 进度测试的下一次计数（1-based）：到 [TEST_PROGRESS_TARGET] 即达标。 */
    fun nextTestProgressCount(): Int {
        testProgressCount = (testProgressCount + 1).coerceAtMost(TEST_PROGRESS_TARGET)
        return testProgressCount
    }

    suspend fun show(
        context: Context,
        entry: EntryReminderTarget,
        day: Long,
        status: EntryReminderStatus?,
        slotMinutes: Int = 0,
    ) {
        post(context, entry, day, status, slotMinutes, test = false)
    }

    /**
     * 「发送测试通知」：立即发一条，60 秒后自动收起，不写任何记录。
     *
     * [progress] = true 时发「进度测试通知」：假记录项目标 3 次、当前 [count] 次，
     * 岛 / 通知栏都会带进度组件；点「+1」只改内存计数并重投（见 [nextTestProgressCount]）。
     */
    suspend fun showTest(
        context: Context,
        progress: Boolean = false,
        count: Int = 1,
        style: hunoia.luno.config.model.notification.NotificationStyle? = null,
    ) {
        val app = context.applicationContext
        if (progress) {
            testProgressCount = count.coerceIn(1, TEST_PROGRESS_TARGET)
        }
        val entry = Entry(
            id = if (progress) TEST_PROGRESS_ENTRY_ID else TEST_ENTRY_ID,
            name = app.getString(R.string.habit_reminder_test_name),
            dailyTarget = if (progress) TEST_PROGRESS_TARGET.toDouble() else 1.0,
            target = if (progress) EntryTarget.TARGET else EntryTarget.DONE,
        )
        val day = java.time.LocalDate.now().toEpochDay()
        val status = if (progress) {
            EntryReminderStatus(
                state = HabitDayState.DUE,
                streakDays = 0,
                count = testProgressCount.toDouble(),
                target = TEST_PROGRESS_TARGET.toDouble(),
            )
        } else {
            null
        }
        post(context, entry.toReminderTarget(), day, status = status, slotMinutes = 0, test = true, style = style)
    }

    /**
     * 焦点鉴权预热：配置里真的会用到岛（全局 / 类型 / 识别规则预设）且能力 READY 时才跑一次。
     * 应用启动时调用；无配置 / 无能力时零开销返回。
     */
    suspend fun warmupIsland(context: Context) {
        val display = runCatching { ConfigProvider.getAdvancedSettings().notificationDisplay }
            .getOrElse { return }
        val rulePresetIds = runCatching {
            ConfigProvider.getActionSettings().recognition.referencedNotifyPresetIds()
        }.getOrDefault(emptySet())
        if (!display.usesIsland(rulePresetIds)) return
        if (ReminderNotifications.probeIslandCapability() != IslandCapability.READY) return
        ReminderNotifications.ensureReminderChannel()
        ReminderNotifications.warmupReminderIsland()
        // 进程被杀可能让聚合摘要与活动通知错位：启动时重算一次（幂等）。
        ReminderNotifications.resyncGroups()
    }

    /**
     * 「+1」后未达标：静默刷新进度（不响铃 / 震动），岛与通知栏都要更新。
     *
     * 岛模式下**必须重投**：不重投就只剩 SystemUI 按 `clickWithCollapse` 收岛，用户看不到
     * 进度变化。重投用短展开把新进度闪一下，到时由系统自动收回胶囊。
     */
    suspend fun refreshProgress(
        context: Context,
        entry: EntryReminderTarget,
        day: Long,
        status: EntryReminderStatus?,
        slotMinutes: Int,
    ) {
        val app = context.applicationContext
        val notificationId = EntryReminderScheduler.notificationId(entry.id)
        if (!ReminderNotifications.isActive(notificationId)) return
        post(
            app,
            entry,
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
        entry: EntryReminderTarget,
        day: Long,
        status: EntryReminderStatus?,
        slotMinutes: Int,
        test: Boolean,
        silent: Boolean = false,
        autoExpandOverride: Boolean? = null,
        expandedSecondsOverride: Int? = null,
        style: hunoia.luno.config.model.notification.NotificationStyle? = null,
    ) {
        val app = context.applicationContext
        val notificationId = EntryReminderScheduler.notificationId(entry.id)
        LunoLog.i(LOG_TAG, "entry reminder show: entry=${entry.id} day=$day slot=$slotMinutes test=$test id=$notificationId")

        val name = entry.name.ifBlank { app.getString(R.string.habit_reminder_title) }
        val body = when {
            test && status == null -> app.getString(R.string.habit_reminder_test_body)
            entry.quickOnly -> app.getString(R.string.entry_reminder_quick_body, name)
            else -> statusText(app, entry, status)
        }
        val target = status?.target ?: entry.target
        val count = status?.count ?: 0.0
        val accentColor = entry.colorSpec.resolveArgb(app)
        val spec =
            NotificationSpec(
                kind = NotificationKind.REMINDER,
                notificationId = notificationId,
                content = NotificationContent(
                    title = if (test) app.getString(R.string.habit_reminder_test_title) else name,
                    text = body,
                    capsuleText = capsuleText(app, entry, status),
                    placeholders = mapOf(
                        "name" to name,
                        "count" to entry.formatValue(count.coerceIn(0.0, target.coerceAtLeast(1.0))),
                        "target" to entry.formatValue(target.coerceAtLeast(1.0)),
                        "streak" to (status?.streakDays ?: 0).toString(),
                    ),
                ),
                ongoing = true,
                accentColor = accentColor,
                autoCancel = test,
                timeoutSeconds = if (test) TEST_TIMEOUT_SECONDS else null,
                autoExpandOverride = autoExpandOverride,
                expandedSecondsOverride = expandedSecondsOverride,
                contentIntentUri = detailIntentUri(app, entry.id, test, openRecord = entry.quickOnly),
                share = IslandShareSpec(
                    title = name,
                    content = body,
                    shareContent = app.getString(R.string.habit_reminder_share_content, name, body),
                ),
                actions = if (entry.quickOnly) emptyList() else buildActions(app, entry, day, slotMinutes, test),
                progress = if (!entry.quickOnly && target > 1.0) {
                    // 进度组件是整数比例（API 限制）：小数数量四舍五入取整，文案另走 formatValue。
                    NotificationProgressSpec(
                        count = kotlin.math.round(count).toInt(),
                        target = kotlin.math.round(target).toInt(),
                        color = accentColor,
                    )
                } else {
                    null
                },
                silent = silent,
                style = style,
            )
        val result = ReminderNotifications.post(app, notificationId, spec)
        LunoLog.i(LOG_TAG, "entry reminder posted: id=$notificationId result=$result test=$test")
    }

    private fun buildActions(
        app: Context,
        entry: EntryReminderTarget,
        day: Long,
        slotMinutes: Int,
        test: Boolean,
    ): List<NotificationActionSpec> = buildList {
        actionIntentUri(app, entry.id, day, slotMinutes, EntryReminderScheduler.ACTION_MARK_DONE)?.let {
            add(
                NotificationActionSpec(
                    key = ACTION_KEY_DONE,
                    title = doneLabel(app, entry),
                    target = NotificationActionTarget.Broadcast(it),
                    // 点了不立刻收岛：先重投新进度，看到变化后再由系统收回胶囊。
                    // 预设槽位显式设置收起行为时以预设为准。
                    collapseOnClick = false,
                ),
            )
        }
        // 普通测试通知只有一个按钮（就是「点击链路能不能走通」的探针）；
        // 进度测试通知带两个，用来验「进度 + 多动作」的真实布局。
        if (!test || isProgressTestEntry(entry.id)) {
            snoozeActionUri(app, entry, day, slotMinutes)?.let {
                add(
                    NotificationActionSpec(
                        key = ACTION_KEY_SNOOZE,
                        title = snoozeLabel(app, entry),
                        target = NotificationActionTarget.Broadcast(it),
                    ),
                )
            }
        }
    }

    /** 胶囊摘要：多次记录项带上进度（`2/5 喝水`）；长度截断由门面按设置统一处理。 */
    private fun capsuleText(app: Context, entry: EntryReminderTarget, status: EntryReminderStatus?): String {
        val name = entry.name.ifBlank { app.getString(R.string.habit_reminder_capsule) }
        if (entry.quickOnly) return name
        val target = status?.target ?: 1.0
        return if (status != null && target > 1.0) {
            "${entry.formatValue(status.count.coerceIn(0.0, target))}/${entry.formatValue(target)} $name"
        } else {
            name
        }
    }

    /** 动作文案：单次记录项点下去就是完成，多次记录项才是「+1」。 */
    private fun doneLabel(app: Context, entry: EntryReminderTarget): String = app.getString(
        if (entry.target > 1.0) R.string.habit_reminder_done else R.string.habit_reminder_complete,
    )

    /** 展开态正文：状态 + 连续天数；多次记录项显示今日进度。 */
    private fun statusText(app: Context, entry: EntryReminderTarget, status: EntryReminderStatus?): String {
        if (status == null) return app.getString(R.string.habit_reminder_status_plain)
        val target = status.target.coerceAtLeast(1.0)
        if (status.target > 1.0) {
            val done = status.count.coerceIn(0.0, target)
            // 通知 / 岛卡片都是单行排版：只给「今日 x/y」，不拼连续天数（会换行）。
            return app.getString(
                R.string.habit_reminder_status_progress_short,
                entry.formatValue(done),
                entry.formatValue(target),
            )
        }
        return when (status.state) {
            HabitDayState.CHECKED,
            HabitDayState.SKIPPED,
            -> app.getString(R.string.habit_reminder_status_plain)

            HabitDayState.INACTIVE -> app.getString(R.string.habit_reminder_status_inactive)

            HabitDayState.OVERDUE ->
                app.getString(
                    if (entry.weeklyStreak) {
                        R.string.habit_reminder_status_overdue_weeks
                    } else {
                        R.string.habit_reminder_status_overdue
                    },
                    status.streakDays,
                )

            HabitDayState.DUE ->
                app.getString(
                    if (entry.weeklyStreak) {
                        R.string.habit_reminder_status_due_weeks
                    } else {
                        R.string.habit_reminder_status_due
                    },
                    status.streakDays,
                )
        }
    }

    private fun detailIntentUri(app: Context, entryId: String, test: Boolean, openRecord: Boolean = false): String? {
        val intent = if (test) {
            Intent().setClassName(app, "hunoia.luno.ui.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            EntryExtras.detailIntent(app, entryId, openRecord = openRecord)
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    private fun actionIntentUri(
        app: Context,
        entryId: String,
        day: Long,
        slotMinutes: Int,
        action: String,
    ): String? {
        val intent = Intent(app, HabitReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EntryReminderScheduler.EXTRA_ENTRY_ID, entryId)
            putExtra(EntryReminderScheduler.EXTRA_DAY, day)
            putExtra(EntryReminderScheduler.EXTRA_SLOT, slotMinutes)
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    /** 「推迟 N 分钟」按钮文案（N 来自记录项设置，支持到 6 小时）。 */
    private fun snoozeLabel(app: Context, entry: EntryReminderTarget): String = formatSnoozeDuration(app, entry.snoozeMinutes)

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

    private fun snoozeActionUri(app: Context, entry: EntryReminderTarget, day: Long, slotMinutes: Int): String? {
        val intent = Intent(app, HabitReminderReceiver::class.java).apply {
            action = EntryReminderScheduler.ACTION_SNOOZE
            putExtra(EntryReminderScheduler.EXTRA_ENTRY_ID, entry.id)
            putExtra(EntryReminderScheduler.EXTRA_DAY, day)
            putExtra(EntryReminderScheduler.EXTRA_SLOT, slotMinutes)
            putExtra(
                EntryReminderScheduler.EXTRA_SNOOZE_MINUTES,
                entry.snoozeMinutes.coerceIn(1, EntryMaxSnoozeMinutes),
            )
        }
        return runCatching { intent.toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()
    }

    /** 当前是否已有该记录项的提醒在通知栏（避免配置流重排时重复补弹 / 覆盖在屏通知）。 */
    fun isShowing(context: Context, entryId: String): Boolean = ReminderNotifications.isActive(EntryReminderScheduler.notificationId(entryId))

    /** 收起通知（「完成」「跳过今天」、当天 0 点或删除 / 关闭记录项时）。 */
    fun cancel(context: Context, entryId: String) {
        ReminderNotifications.cancel(context, EntryReminderScheduler.notificationId(entryId))
    }

    private const val ACTION_KEY_DONE = "habit_done"
    private const val ACTION_KEY_SNOOZE = "habit_snooze"

    /** 「+1」进度重投时大岛停留秒数：够看清进度变化，又不让岛赖着不走。 */
    private const val PROGRESS_CONFIRM_SECONDS = 2

    /** 提醒层最小的记录项形状（[Entry] 映射到这里）。 */
    data class EntryReminderTarget(
        val id: String,
        val name: String,
        val colorSpec: ColorSpec,
        /** 当日目标：打卡 = 次数，计数 = 数量（Double，可带小数）。 */
        val target: Double,
        val snoozeMinutes: Int,
        /** 记数 / 随记等只记录型：只提醒「今天还没记录」，不带 +1 / 推迟动作。 */
        val quickOnly: Boolean = false,
        val decimals: Int = 0,
        val unit: String = "",
        /** 计数型（整数展示，不显示小数）。 */
        val integerOnly: Boolean = true,
        /** 连击单位是周（每周 N 次模式）。 */
        val weeklyStreak: Boolean = false,
    ) {
        fun formatValue(value: Double): String = formatEntryValue(value, decimals, unit, integerOnly)
    }
}

/** 一条提醒所需的记录项状态快照（接收器从配置派生，通知器只负责排版）。 */
data class EntryReminderStatus(
    val state: HabitDayState,
    val streakDays: Long,
    /** 当天已完成值（次数 / 数量）；单次记录项 = 0 / 1。 */
    val count: Double = 0.0,
    /** 当天目标；1 表示单次记录项。 */
    val target: Double = 1.0,
)
