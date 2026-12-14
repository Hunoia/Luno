package hunoia.luno.records.habit

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.records.Habit
import hunoia.luno.config.model.records.HabitDefaultSnoozeMinutes
import hunoia.luno.config.model.records.HabitMaxDailyTarget
import hunoia.luno.config.model.records.HabitMaxReminders
import hunoia.luno.config.model.records.HabitMaxSnoozeMinutes
import hunoia.luno.config.model.records.HabitMinSnoozeMinutes
import hunoia.luno.config.model.records.HabitReminderTime
import hunoia.luno.config.model.records.HabitType
import hunoia.luno.config.model.records.normalizeReminderTimes
import hunoia.luno.records.R
import hunoia.luno.records.domain.HabitCenter
import hunoia.luno.records.ui.SnoozeDurationDialog
import hunoia.luno.records.ui.snoozeDurationLabel
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 习惯编辑：新增（habitId 空）或编辑。字段 = 名字 / 颜色 / 每 x 日 / 每日次数 /
 * 多个提醒时间 / 推迟时长。入口是详情页顶栏（新建走主页功能球 / 空态）；
 * 近 30 天补卡与热力图在 [HabitDetailScreen]，今日打卡在 [HabitListContent]。
 *
 * **即时保存**：没有保存按钮。字段改动防抖 400ms 写盘，返回 / 系统返回 / onStop
 * 都会先 flush；新建习惯在名字首次非空时立即创建（空名退出不落库）。删除前先停
 * 自动保存，避免删除后又被 onStop 写回来。
 *
 * 一屏一个状态类型 [HabitEditState]（architecture §8.4）：字段草稿优先，缺省回退到
 * 已加载的 [Habit]——配置流兜底帧可能还没有真值，否则会被空值初始化导致重进丢内容
 * （ui-guidelines §3.2 第 6 条）。
 * 增删改与打卡写入走 [HabitCenter] 门面（配置写入，不走 Action / Dispatcher）。
 */
@Composable
fun HabitEditScreen(
    habitId: String?,
    onBack: () -> Unit,
) {
    val config by HabitCenter.habitConfig.collectAsStateWithLifecycle(initialValue = HabitCenter.latestHabitConfig())
    val scope = rememberCoroutineScope()
    val writeMutex = remember { Mutex() }
    val flushHolder = remember { FlushJobHolder() }
    val state = rememberSaveable(habitId, saver = HabitEditStateSaver) { HabitEditState() }
    val isNew = habitId == null
    val persistedId = state.createdId ?: habitId
    val habit = persistedId?.let { config.habitById(it) }

    val shownName = state.name ?: habit?.name.orEmpty()
    val shownColorSpec = ColorSpec(
        source = state.colorSourceName?.let { ColorSource.valueOf(it) }
            ?: habit?.colorSource ?: ColorSource.Custom,
        themeKey = state.colorThemeKeyName?.let { ThemeColorKey.valueOf(it) }
            ?: habit?.colorThemeKey ?: ThemeColorKey.Primary,
        customColor = state.colorArgb ?: habit?.color ?: Habit().color,
    )
    // 日历点阵用「当前编辑中的值」即时预览，写盘前所见即所得。
    val shownInterval = state.interval ?: habit?.interval ?: 1
    // 旧数据没有 type（默认 BOOLEAN）但可能设过 >1 的目标次数：按目标次数回推为次数型。
    // 只是读时口径，不改写存量数据；新数据正常用 [Habit.type]。
    val baseType = state.type
        ?: habit?.let { if (it.dailyTarget > 1) HabitType.COUNT else it.type }
        ?: HabitType.BOOLEAN
    val shownType = baseType
    val shownTarget = if (shownType == HabitType.BOOLEAN) {
        1
    } else {
        state.dailyTarget ?: habit?.dailyTarget ?: 1
    }
    val shownReminderEnabled = state.reminderEnabled ?: habit?.reminderEnabled ?: false
    val shownReminders = normalizeReminderTimes(
        state.reminders ?: habit?.reminders ?: emptyList(),
    )
    val shownSnoozeMinutes = state.snoozeMinutes ?: habit?.snoozeMinutes ?: HabitDefaultSnoozeMinutes

    fun draftHabit(base: Habit?, newId: String? = null): Habit {
        val seed = base ?: Habit(
            id = newId ?: UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(),
        )
        val colorSpec = ColorSpec(
            source = state.colorSourceName?.let { ColorSource.valueOf(it) }
                ?: seed.colorSource,
            themeKey = state.colorThemeKeyName?.let { ThemeColorKey.valueOf(it) }
                ?: seed.colorThemeKey,
            customColor = state.colorArgb ?: seed.color,
        )
        val typedName = state.name ?: seed.name
        // 已创建后清空名字保留最后有效名：typedName 为空时回退到 seed.name。
        val name = typedName.trim().ifBlank { seed.name }
        return seed.copy(
            name = name,
            color = colorSpec.customColor,
            colorSource = colorSpec.source,
            colorThemeKey = colorSpec.themeKey,
            type = baseType,
            interval = (state.interval ?: seed.interval).coerceIn(1, 30),
            dailyTarget = ((state.dailyTarget ?: seed.dailyTarget).coerceIn(1, HabitMaxDailyTarget))
                .let { if (baseType == HabitType.BOOLEAN) 1 else it },
            reminderEnabled = state.reminderEnabled ?: seed.reminderEnabled,
            reminders = normalizeReminderTimes(state.reminders ?: seed.reminders),
            snoozeMinutes = (state.snoozeMinutes ?: seed.snoozeMinutes)
                .coerceIn(HabitMinSnoozeMinutes, HabitMaxSnoozeMinutes),
        )
    }

    suspend fun flush() {
        if (state.deleted) return
        writeMutex.withLock {
            if (state.deleted) return
            val latest = runCatching { HabitCenter.getHabitConfig() }.getOrNull() ?: return
            val targetId = state.createdId ?: habitId
            val base = targetId?.let { latest.habitById(it) }
            // 正在编辑的既有习惯被外部删除了：不要把它重新创建出来。
            if (habitId != null && state.createdId == null && base == null) return
            val draft = draftHabit(base, newId = state.createdId)
            if (draft.name.isBlank()) return
            if (base != null) {
                val updated = draft.copy(id = base.id, createdAt = base.createdAt)
                if (updated != base) HabitCenter.updateHabit(updated)
            } else if (state.createdId != null && !state.createdPersisted) {
                HabitCenter.addHabit(draft)
                state.createdPersisted = true
            }
        }
    }

    fun scheduleFlush(delayMs: Long = 400L) {
        flushHolder.job?.cancel()
        flushHolder.job = scope.launch {
            delay(delayMs)
            flush()
        }
    }

    fun flushNow() {
        flushHolder.job?.cancel()
        flushHolder.job = scope.launch { flush() }
    }

    fun handleBack() {
        flushHolder.job?.cancel()
        scope.launch {
            flush()
            onBack()
        }
    }

    // 应用退到后台 / 被系统收起时也要把最后一次编辑落盘。
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flushNow() }
    BackHandler(onBack = ::handleBack)

    val scheme = MaterialTheme.colorScheme

    LunoPage(
        title = stringResource(
            if (isNew && state.createdId == null) {
                R.string.habit_create_title
            } else {
                R.string.habit_edit_title
            },
        ),
        onBack = ::handleBack,
        actions = {
            if (habit != null) {
                PressIconButton(
                    onClick = { state.dialog = HabitEditDialog.Delete },
                ) {
                    Icon(
                        imageVector = LunoIcons.Delete.vector,
                        contentDescription = stringResource(R.string.habit_delete),
                    )
                }
            }
        },
        dialogs = {
            // 删除确认；弹层共用一个槽位，天然互斥（ui-guidelines §3.2-5 / §4.4）。
            if (state.dialog == HabitEditDialog.Delete) {
                if (habit != null) {
                    ConfirmDialog(
                        title = stringResource(R.string.habit_delete),
                        text = stringResource(R.string.habit_delete_confirm),
                        destructive = true,
                        onDismissRequest = { state.dialog = null },
                        onConfirm = {
                            // 先停自动保存，避免删除后 onStop 又把习惯写回来。
                            state.deleted = true
                            flushHolder.job?.cancel()
                            scope.launch {
                                HabitCenter.deleteHabit(habit.id)
                                onBack()
                            }
                        },
                    )
                }
            }
            if (state.dialog is HabitEditDialog.Time) {
                val initial = (state.dialog as? HabitEditDialog.Time)?.reminderIndex?.let { shownReminders.getOrNull(it) }
                    ?: nextReminderTime(shownReminders)
                HabitTimePickerDialog(
                    initialHour = initial.hour,
                    initialMinute = initial.minute,
                    onDismiss = { state.dialog = null },
                    onConfirm = { hour, minute ->
                        val index = (state.dialog as? HabitEditDialog.Time)?.reminderIndex
                        val updated = if (index != null && index in shownReminders.indices) {
                            shownReminders.toMutableList().also {
                                it[index] = HabitReminderTime(hour, minute)
                            }
                        } else {
                            shownReminders + HabitReminderTime(hour, minute)
                        }
                        state.reminders = normalizeReminderTimes(updated)
                        state.dialog = null
                        flushNow()
                    },
                )
            }
            if (state.dialog == HabitEditDialog.Snooze) {
                SnoozeDurationDialog(
                    initialMinutes = shownSnoozeMinutes,
                    onDismiss = { state.dialog = null },
                    onConfirm = { minutes ->
                        state.snoozeMinutes = minutes
                        state.dialog = null
                        flushNow()
                    },
                )
            }
        },
        sheets = {
            if (state.dialog == HabitEditDialog.Color) {
                ColorPickerBottomSheet(
                    onDismissRequest = { state.dialog = null },
                    onCopyColor = { hex ->
                        hunoia.luno.clipboard.ClipboardCenter.writeTextImmediate(hex, "Luno color")
                    },
                    initialSelection = shownColorSpec.toInitialSelection(scheme),
                    onColorSelected = { selection ->
                        val colorSpec = selection.toColorSpec(scheme)
                        state.colorArgb = colorSpec.customColor
                        state.colorSourceName = colorSpec.source.name
                        state.colorThemeKeyName = colorSpec.themeKey.name
                        state.dialog = null
                        scheduleFlush()
                    },
                )
            }
        },
    ) {
        column(bottomContentPadding = ContentBottom) {
            section {
                inputRow(
                    label = stringResource(R.string.habit_name),
                    value = shownName,
                    onValueChange = { value ->
                        state.name = value
                        val needsCreate = state.createdId == null && isNew && value.trim().isNotEmpty()
                        if (needsCreate) {
                            // 新建习惯名字首次非空即创建，先落一个稳定 id。
                            state.createdId = UUID.randomUUID().toString()
                            state.createdPersisted = false
                            flushNow()
                        } else {
                            scheduleFlush()
                        }
                    },
                    placeholder = stringResource(R.string.habit_name_hint),
                )
            }
            section {
                row(
                    title = stringResource(R.string.habit_color),
                    leading = {
                        Box(
                            Modifier
                                .size(MarkColorSize)
                                .clip(CircleShape)
                                .background(shownColorSpec.toColor()),
                        )
                    },
                    onClick = { state.dialog = HabitEditDialog.Color },
                )
            }
            section(title = stringResource(R.string.habit_interval)) {
                sliderRow(
                    value = shownInterval.toFloat(),
                    onValueChange = {
                        state.interval = it.roundToInt().coerceIn(1, 30)
                        scheduleFlush()
                    },
                    text = pluralStringResource(R.plurals.habit_interval_summary, shownInterval, shownInterval),
                    valueRange = 1f..30f,
                    steps = 28,
                )
            }
            section(title = stringResource(R.string.habit_daily_target)) {
                switchRow(
                    title = stringResource(R.string.habit_type_count),
                    subtitle = stringResource(R.string.habit_type_count_desc),
                    checked = shownType == HabitType.COUNT,
                    onCheckedChange = { enabled ->
                        state.type = if (enabled) HabitType.COUNT else HabitType.BOOLEAN
                        if (!enabled) state.dailyTarget = 1
                        scheduleFlush()
                    },
                )
                if (shownType == HabitType.COUNT) {
                    sliderRow(
                        value = shownTarget.toFloat(),
                        onValueChange = {
                            state.dailyTarget = it.roundToInt().coerceIn(1, HabitMaxDailyTarget)
                            scheduleFlush()
                        },
                        text = pluralStringResource(R.plurals.habit_daily_target_summary, shownTarget, shownTarget),
                        valueRange = 1f..HabitMaxDailyTarget.toFloat(),
                        steps = HabitMaxDailyTarget - 2,
                    )
                }
            }
            section(title = stringResource(R.string.habit_reminder)) {
                switchRow(
                    title = stringResource(R.string.habit_reminder_enable),
                    checked = shownReminderEnabled,
                    onCheckedChange = { enabled ->
                        state.reminderEnabled = enabled
                        if (enabled && shownReminders.isEmpty()) {
                            state.reminders = listOf(HabitReminderTime())
                        }
                        scheduleFlush()
                    },
                )
                if (shownReminderEnabled) {
                    shownReminders.forEachIndexed { index, reminder ->
                        row(
                            title = stringResource(R.string.habit_reminder_time),
                            subtitle = stringResource(
                                R.string.habit_reminder_time_value,
                                reminder.hour,
                                reminder.minute,
                            ),
                            onClick = { state.dialog = HabitEditDialog.Time(index) },
                            trailing = {
                                PressIconButton(
                                    onClick = {
                                        state.reminders = normalizeReminderTimes(
                                            shownReminders.filterIndexed { i, _ -> i != index },
                                        )
                                        flushNow()
                                    },
                                ) {
                                    Icon(
                                        imageVector = LunoIcons.Close.vector,
                                        contentDescription = stringResource(R.string.habit_reminder_delete),
                                    )
                                }
                            },
                        )
                    }
                    val atMax = shownReminders.size >= HabitMaxReminders
                    row(
                        title = stringResource(R.string.habit_reminder_add),
                        subtitle = if (atMax) stringResource(R.string.habit_reminder_max) else "",
                        icon = LunoIcons.Add,
                        enabled = !atMax,
                        onClick = { state.dialog = HabitEditDialog.Time(null) },
                    )
                    row(
                        title = stringResource(R.string.habit_snooze),
                        subtitle = snoozeDurationLabel(shownSnoozeMinutes),
                        onClick = { state.dialog = HabitEditDialog.Snooze },
                    )
                }
            }
        }
    }
}

/**
 * 提醒时间选择：M3 表盘（[LunoTimePicker]）装在底部锚定卡片里。
 *
 * 只走底部锚定卡片承载，不用 M3 默认居中 AlertDialog
 *（ui-guidelines §4.4 禁止直接用默认居中弹窗）。
 */
@Composable
private fun HabitTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val state = rememberLunoTimePickerState(initialHour, initialMinute)
    AnchoredDialog(
        onDismiss = onDismiss,
    ) { dismiss ->
        Text(
            text = stringResource(R.string.habit_reminder_time),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoTimePicker(state = state)
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(state.hour, state.minute)
                dismiss()
            },
        )
    }
}

/** 新增提醒时的默认时间：最后一个时间 + 1 小时（空列表用 20:00）。 */
private fun nextReminderTime(times: List<HabitReminderTime>): HabitReminderTime {
    val last = times.maxByOrNull { it.minutesOfDay } ?: return HabitReminderTime()
    val total = (last.minutesOfDay + 60) % (24 * 60)
    return HabitReminderTime(total / 60, total % 60)
}

/** 自动保存的挂起任务句柄：不放进 Compose state，避免每次排期都触发重组。 */
private class FlushJobHolder {
    var job: Job? = null
}

/** 一屏一个状态类型：字段草稿、颜色选择、确认弹层全在这里（architecture §8.4）。 */
@Stable
internal class HabitEditState(
    name: String? = null,
    colorArgb: Int? = null,
    colorSourceName: String? = null,
    colorThemeKeyName: String? = null,
    type: HabitType? = null,
    interval: Int? = null,
    dailyTarget: Int? = null,
    reminderEnabled: Boolean? = null,
    reminders: List<HabitReminderTime>? = null,
    snoozeMinutes: Int? = null,
    createdId: String? = null,
    createdPersisted: Boolean = false,
) {
    var name by mutableStateOf(name)
    var colorArgb by mutableStateOf(colorArgb)
    var colorSourceName by mutableStateOf(colorSourceName)
    var colorThemeKeyName by mutableStateOf(colorThemeKeyName)
    var type by mutableStateOf(type)
    var interval by mutableStateOf(interval)
    var dailyTarget by mutableStateOf(dailyTarget)
    var reminderEnabled by mutableStateOf(reminderEnabled)
    var reminders by mutableStateOf(reminders)
    var snoozeMinutes by mutableStateOf(snoozeMinutes)
    var createdId by mutableStateOf(createdId)
    var createdPersisted by mutableStateOf(createdPersisted)
    var deleted by mutableStateOf(false)

    /** 同一时刻最多一个弹层（ui-guidelines §3.2-5）：用一个槽位代替 5 个布尔。 */
    var dialog by mutableStateOf<HabitEditDialog?>(null)
}

/** 习惯编辑页的弹层：颜色 / 删除 / 推迟时长 / 提醒时间（带被编辑的下标）。 */
internal sealed interface HabitEditDialog {
    data object Color : HabitEditDialog

    data object Delete : HabitEditDialog

    data object Snooze : HabitEditDialog

    data class Time(val reminderIndex: Int?) : HabitEditDialog
}

/** 只保存字段草稿；弹层是瞬态，重建后不恢复。新建 id 也要存，避免进程重建后重复创建。 */
private val HabitEditStateSaver: Saver<HabitEditState, Bundle> = Saver(
    save = { state ->
        Bundle().apply {
            putString("name", state.name)
            state.colorArgb?.let { putInt("color", it) }
            putString("colorSource", state.colorSourceName)
            putString("colorThemeKey", state.colorThemeKeyName)
            putString("type", state.type?.name)
            state.interval?.let { putInt("interval", it) }
            state.dailyTarget?.let { putInt("dailyTarget", it) }
            state.reminderEnabled?.let { putBoolean("reminderEnabled", it) }
            state.reminders?.let { reminders ->
                putStringArrayList(
                    "reminders",
                    ArrayList(reminders.map { "${it.hour}:${it.minute}" }),
                )
            }
            state.snoozeMinutes?.let { putInt("snoozeMinutes", it) }
            putString("createdId", state.createdId)
            putBoolean("createdPersisted", state.createdPersisted)
        }
    },
    restore = { bundle ->
        HabitEditState(
            name = bundle.getString("name"),
            colorArgb = if (bundle.containsKey("color")) bundle.getInt("color") else null,
            colorSourceName = bundle.getString("colorSource"),
            colorThemeKeyName = bundle.getString("colorThemeKey"),
            type = bundle.getString("type")?.let { runCatching { HabitType.valueOf(it) }.getOrNull() },
            interval = if (bundle.containsKey("interval")) bundle.getInt("interval") else null,
            dailyTarget = if (bundle.containsKey("dailyTarget")) bundle.getInt("dailyTarget") else null,
            reminderEnabled = if (bundle.containsKey("reminderEnabled")) bundle.getBoolean("reminderEnabled") else null,
            reminders = bundle.getStringArrayList("reminders")?.mapNotNull { entry ->
                val parts = entry.split(":")
                val hour = parts.getOrNull(0)?.toIntOrNull()
                val minute = parts.getOrNull(1)?.toIntOrNull()
                if (hour != null && minute != null) HabitReminderTime(hour, minute) else null
            },
            snoozeMinutes = if (bundle.containsKey("snoozeMinutes")) bundle.getInt("snoozeMinutes") else null,
            createdId = bundle.getString("createdId"),
            createdPersisted = bundle.getBoolean("createdPersisted", false),
        )
    },
)
