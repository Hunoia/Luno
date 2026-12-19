package hunoia.luno.records.record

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
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryDefaultSnoozeMinutes
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryFieldKind
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.EntryMaxDailyTarget
import hunoia.luno.config.model.records.EntryMaxDecimals
import hunoia.luno.config.model.records.EntryMaxDerivedFields
import hunoia.luno.config.model.records.EntryMaxMeasuredFields
import hunoia.luno.config.model.records.EntryMaxReminders
import hunoia.luno.config.model.records.EntryMaxSnoozeMinutes
import hunoia.luno.config.model.records.EntryMaxSteps
import hunoia.luno.config.model.records.EntryMinSnoozeMinutes
import hunoia.luno.config.model.records.EntryReminderTime
import hunoia.luno.config.model.records.EntryStep
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.normalizeReminderTimes
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.records.R
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.habit.HabitTimePickerDialog
import hunoia.luno.records.habit.nextReminderTime
import hunoia.luno.records.ui.SnoozeDurationDialog
import hunoia.luno.records.ui.snoozeDurationLabel
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 记录项编辑：新增（entryId 空）或编辑。
 *
 * 编辑页只暴露四个预设（「记录方式」）+ 该预设相关的字段：
 * - 打卡：名称 / 颜色 / 每 x 日 / 提醒；
 * - 步进计数：步长列表（默认 1/10/100 可选）、是否可减、每日目标；
 * - 记数：单位、目标方向、提醒；
 * - 随记：标签（记录项级定义）、是否定时提醒（点击打开快速输入）。
 *
 * **即时保存**：没有保存按钮。字段改动防抖 400ms 写盘，返回 / 系统返回 / onStop 都会先 flush；
 * 新建在名字首次非空时立即创建（空名退出不落库）。删除前先停自动保存。
 *
 * 第一期底层仍分别落在旧习惯 / 旧趋势域（迁移后切换到 [EntryCenter] 的 Room 事件）。
 */
@Composable
fun EntryEditScreen(
    entryId: String?,
    onBack: () -> Unit,
) {
    val liveConfig by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val scope = rememberCoroutineScope()
    val writeMutex = remember { Mutex() }
    val flushHolder = remember { FlushJobHolder() }
    val state = rememberSaveable(entryId, saver = EntryEditStateSaver) { EntryEditState() }
    val isNew = entryId == null
    val persistedId = state.createdId ?: entryId
    val baseEntry = persistedId?.let { liveConfig.entryById(it) }

    val shownName = state.name ?: baseEntry?.name.orEmpty()
    val shownColorSpec = ColorSpec(
        source = state.colorSourceName?.let { ColorSource.valueOf(it) }
            ?: baseEntry?.colorSource ?: ColorSource.Custom,
        themeKey = state.colorThemeKeyName?.let { ThemeColorKey.valueOf(it) }
            ?: baseEntry?.colorThemeKey ?: ThemeColorKey.Primary,
        customColor = state.colorArgb ?: baseEntry?.color ?: Entry().color,
    )
    val shownForm = state.form?.let { EntryForm.valueOf(it) } ?: baseEntry?.form ?: EntryForm.CHECK
    val shownInterval = state.interval ?: baseEntry?.interval ?: 1
    val shownTargetMode = state.targetMode?.let { EntryTarget.valueOf(it) }
        ?: baseEntry?.target ?: defaultTargetForForm(shownForm)
    val shownDailyTarget = state.dailyTarget?.toInt()
        ?: baseEntry?.dailyTarget?.toInt()?.coerceAtLeast(1)
        ?: 1
    val shownSteps = state.steps
        ?: baseEntry?.safeSteps?.map { it.step }?.ifEmpty { null }
        ?: listOf(1.0)
    val shownUnit = state.unit ?: baseEntry?.unit.orEmpty()
    val shownAllowNegative = state.allowNegative ?: baseEntry?.allowNegative ?: true
    val shownTags = state.tags ?: baseEntry?.tags ?: emptyList()
    val shownReminderEnabled = state.reminderEnabled ?: baseEntry?.reminderEnabled ?: false
    val shownReminders = normalizeReminderTimes(state.reminders ?: baseEntry?.reminders ?: emptyList())
    val shownSnoozeMinutes = state.snoozeMinutes ?: baseEntry?.snoozeMinutes ?: EntryDefaultSnoozeMinutes
    val shownDirection = state.direction?.let { EntryGoalDirection.valueOf(it) }
        ?: baseEntry?.goalDirection ?: EntryGoalDirection.NEUTRAL
    val shownDecimals = state.decimals ?: baseEntry?.decimals ?: 1
    var editingField by remember { mutableStateOf<EntryField?>(null) }
    var showFields by remember { mutableStateOf(false) }
    val currentFields: List<EntryField> = state.fields
        ?: baseEntry?.fields?.ifEmpty { null }
        ?: listOf(EntryField(id = "f1", name = shownName))

    fun draftEntry(base: Entry?, newId: String? = null): Entry {
        val seed = base ?: Entry(
            id = newId ?: UUID.randomUUID().toString(),
            createdAt = System.currentTimeMillis(),
        )
        val typedName = state.name ?: seed.name
        val name = typedName.trim().ifBlank { seed.name }
        val colorSpec = ColorSpec(
            source = state.colorSourceName?.let { ColorSource.valueOf(it) } ?: seed.colorSource,
            themeKey = state.colorThemeKeyName?.let { ThemeColorKey.valueOf(it) } ?: seed.colorThemeKey,
            customColor = state.colorArgb ?: seed.color,
        )
        val form = state.form?.let { EntryForm.valueOf(it) } ?: seed.form
        val target = state.targetMode?.let { EntryTarget.valueOf(it) } ?: seed.target
        val dailyTarget = state.dailyTarget?.toInt()
            ?: seed.dailyTarget.toInt().coerceAtLeast(1)
        val steps = state.steps
            ?: seed.safeSteps.map { it.step }.ifEmpty { null }
            ?: listOf(1.0)
        val fields = state.fields
            ?: seed.fields?.ifEmpty { null }
            ?: listOf(EntryField(id = "f1", name = name))
        val reminderEnabled = state.reminderEnabled ?: seed.reminderEnabled
        return seed.copy(
            name = name,
            color = colorSpec.customColor,
            colorSource = colorSpec.source,
            colorThemeKey = colorSpec.themeKey,
            form = form,
            target = target,
            interval = (state.interval ?: seed.interval).coerceIn(1, 30),
            dailyTarget = when (target) {
                EntryTarget.TARGET -> dailyTarget.coerceIn(1, EntryMaxDailyTarget).toDouble()
                EntryTarget.DONE -> 1.0
                EntryTarget.LOG_ONLY -> 0.0
            },
            steps = if (form == EntryForm.STEP) steps.map { EntryStep(it) } else emptyList(),
            stepIndex = (state.stepIndex ?: seed.stepIndex).coerceIn(0, (steps.size - 1).coerceAtLeast(0)),
            unit = (state.unit ?: seed.unit).trim(),
            decimals = state.decimals ?: seed.decimals,
            goalDirection = state.direction?.let { EntryGoalDirection.valueOf(it) } ?: seed.goalDirection,
            allowNegative = state.allowNegative ?: seed.allowNegative,
            fields = if (form == EntryForm.NUMBER) fields else seed.fields.orEmpty(),
            tags = state.tags ?: seed.tags,
            reminderEnabled = reminderEnabled,
            reminders = if (reminderEnabled) {
                normalizeReminderTimes(state.reminders ?: seed.reminders)
            } else {
                seed.reminders
            },
            snoozeMinutes = (state.snoozeMinutes ?: seed.snoozeMinutes)
                .coerceIn(EntryMinSnoozeMinutes, EntryMaxSnoozeMinutes),
        ).normalized()
    }

    suspend fun flush() {
        if (state.deleted) return
        writeMutex.withLock {
            if (state.deleted) return
            val latest = runCatching { EntryCenter.getConfig() }.getOrNull() ?: return
            val targetId = state.createdId ?: entryId
            val base = targetId?.let { latest.entryById(it) }
            // 正在编辑的既有记录项被外部删除了：不要把它重新创建出来。
            if (entryId != null && state.createdId == null && base == null) return
            val draft = draftEntry(base = base, newId = state.createdId)
            if (draft.name.isBlank()) return
            if (base != null) {
                val updated = draft.copy(id = base.id, createdAt = base.createdAt)
                if (updated != base) EntryCenter.upsertEntry(updated)
            } else if (state.createdId != null && !state.createdPersisted) {
                EntryCenter.upsertEntry(draft)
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

    fun moveField(field: EntryField, delta: Int) {
        val sameKind = currentFields.withIndex().filter { it.value.kind == field.kind }.map { it.index }
        val pos = sameKind.indexOfFirst { currentFields[it].id == field.id }
        val otherPos = pos + delta
        if (pos < 0 || otherPos !in sameKind.indices) return
        val targetIndex = sameKind[otherPos]
        val next = currentFields.toMutableList()
        val tmp = next[pos.let { sameKind[it] }]
        next[sameKind[pos]] = next[targetIndex]
        next[targetIndex] = tmp
        state.fields = next
        editingField = null
        flushNow()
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
                R.string.entry_create_title
            } else {
                R.string.entry_edit_title
            },
        ),
        onBack = ::handleBack,
        actions = {
            if (baseEntry != null) {
                PressIconButton(
                    onClick = { state.dialog = EntryEditDialog.Delete },
                ) {
                    Icon(
                        imageVector = LunoIcons.Delete.vector,
                        contentDescription = stringResource(R.string.entry_delete),
                    )
                }
            }
        },
        dialogs = {
            if (state.dialog == EntryEditDialog.Delete) {
                if (baseEntry != null) {
                    ConfirmDialog(
                        title = stringResource(R.string.entry_delete),
                        text = stringResource(R.string.entry_delete_confirm),
                        destructive = true,
                        onDismissRequest = { state.dialog = null },
                        onConfirm = {
                            state.deleted = true
                            flushHolder.job?.cancel()
                            scope.launch {
                                EntryCenter.deleteEntry(baseEntry.id)
                                onBack()
                            }
                        },
                    )
                }
            }
            val dialog = state.dialog
            if (dialog is EntryEditDialog.Time) {
                val initial = dialog.reminderIndex?.let { shownReminders.getOrNull(it) }
                    ?: nextReminderTime(shownReminders)
                HabitTimePickerDialog(
                    initialHour = initial.hour,
                    initialMinute = initial.minute,
                    onDismiss = { state.dialog = null },
                    onConfirm = { hour, minute ->
                        val index = dialog.reminderIndex
                        val updated = if (index != null && index in shownReminders.indices) {
                            shownReminders.toMutableList().also {
                                it[index] = EntryReminderTime(hour, minute)
                            }
                        } else {
                            shownReminders + EntryReminderTime(hour, minute)
                        }
                        state.reminders = normalizeReminderTimes(updated)
                        state.dialog = null
                        flushNow()
                    },
                )
            }
            editingField?.let { field ->
                val sameKindIndices = currentFields.withIndex().filter { it.value.kind == field.kind }.map { it.index }
                val posInKind = sameKindIndices.indexOfFirst { currentFields[it].id == field.id }
                val existing = currentFields.any { it.id == field.id }
                EntryFieldEditorDialog(
                    field = field,
                    measuredFields = currentFields.filter { it.isMeasured },
                    onDismiss = { editingField = null },
                    onSave = { next ->
                        state.fields = if (existing) {
                            currentFields.map { if (it.id == next.id) next else it }
                        } else {
                            currentFields + next
                        }
                        editingField = null
                        flushNow()
                    },
                    onMoveUp = if (existing && posInKind > 0) ({ moveField(field, -1) }) else null,
                    onMoveDown = if (existing && posInKind in 0 until sameKindIndices.lastIndex) ({ moveField(field, 1) }) else null,
                )
            }
            if (dialog == EntryEditDialog.Snooze) {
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
            if (dialog == EntryEditDialog.Tag) {
                EntryTextInputDialog(
                    title = stringResource(R.string.entry_tag_dialog_title),
                    label = stringResource(R.string.entry_tag_name),
                    placeholder = stringResource(R.string.entry_tag_name_hint),
                    initial = "",
                    validate = { raw ->
                        val tag = raw.trim().take(20)
                        if (tag.isEmpty()) {
                            null
                        } else {
                            state.tags = (shownTags + tag).distinct().take(hunoia.luno.config.model.records.EntryMaxTags)
                            flushNow()
                            tag
                        }
                    },
                    onDismiss = { state.dialog = null },
                )
            }
            if (dialog == EntryEditDialog.StepCustom) {
                EntryTextInputDialog(
                    title = stringResource(R.string.entry_step_custom),
                    label = stringResource(R.string.entry_step_custom),
                    placeholder = "1",
                    initial = "",
                    validate = { raw ->
                        val step = raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
                        if (step == null) {
                            showToast(R.string.entry_step_invalid)
                            null
                        } else if (shownSteps.size >= EntryMaxSteps && step !in shownSteps) {
                            showToast(R.string.trend_field_too_many)
                            null
                        } else {
                            state.steps = (shownSteps + step).distinct().sorted().take(EntryMaxSteps)
                            state.stepIndex = 0
                            flushNow()
                            step.toString()
                        }
                    },
                    onDismiss = { state.dialog = null },
                )
            }
        },
        sheets = {
            if (state.dialog == EntryEditDialog.Color) {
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
            section(title = stringResource(R.string.entry_form)) {
                EntryForm.entries.forEach { form ->
                    selectableRow(
                        title = stringResource(formLabelRes(form)),
                        subtitle = stringResource(formDescRes(form)),
                        selected = form == shownForm,
                        singleSelect = true,
                        onSelectedChange = {
                            if (form != shownForm) {
                                state.form = form.name
                                state.targetMode = defaultTargetForForm(form).name
                                state.dailyTarget = if (form == EntryForm.STEP) {
                                    shownDailyTarget.coerceAtLeast(8).toDouble()
                                } else {
                                    null
                                }
                                state.steps = if (form == EntryForm.STEP) listOf(1.0) else null
                                state.stepIndex = 0
                                scheduleFlush()
                            }
                        },
                    )
                }
            }
            section {
                inputRow(
                    label = stringResource(R.string.entry_name),
                    value = shownName,
                    onValueChange = { value ->
                        state.name = value
                        val needsCreate = state.createdId == null && isNew && value.trim().isNotEmpty()
                        if (needsCreate) {
                            state.createdId = UUID.randomUUID().toString()
                            state.createdPersisted = false
                            flushNow()
                        } else {
                            scheduleFlush()
                        }
                    },
                    placeholder = stringResource(R.string.entry_name_hint),
                )
                row(
                    title = stringResource(R.string.entry_color),
                    leading = {
                        Box(
                            Modifier
                                .size(MarkColorSize)
                                .clip(CircleShape)
                                .background(shownColorSpec.toColor()),
                        )
                    },
                    onClick = { state.dialog = EntryEditDialog.Color },
                )
            }
            if (shownForm == EntryForm.STEP) {
                section(title = stringResource(R.string.entry_target)) {
                    row(
                        title = stringResource(R.string.entry_target_mode),
                        subtitle = stringResource(R.string.entry_target_mode_hint),
                        onClick = {
                            state.targetMode = if (shownTargetMode == EntryTarget.TARGET) {
                                EntryTarget.LOG_ONLY.name
                            } else {
                                EntryTarget.TARGET.name
                            }
                            scheduleFlush()
                        },
                    )
                    if (shownTargetMode == EntryTarget.TARGET) {
                        sliderRow(
                            value = shownDailyTarget.toFloat(),
                            onValueChange = {
                                state.dailyTarget = it.roundToInt().coerceIn(1, EntryMaxDailyTarget).toDouble()
                                scheduleFlush()
                            },
                            text = pluralStringResource(R.plurals.habit_daily_target_summary, shownDailyTarget, shownDailyTarget),
                            valueRange = 1f..EntryMaxDailyTarget.toFloat(),
                            steps = EntryMaxDailyTarget - 2,
                        )
                    }
                }
                section(title = stringResource(R.string.entry_steps)) {
                    val presets = listOf(1.0, 10.0, 100.0)
                    presets.forEach { preset ->
                        selectableRow(
                            title = "+$preset",
                            selected = preset in shownSteps,
                            onSelectedChange = {
                                val next = if (preset in shownSteps) shownSteps - preset else (shownSteps + preset).take(EntryMaxSteps)
                                if (next.isNotEmpty()) {
                                    state.steps = next.sorted()
                                    state.stepIndex = 0
                                    scheduleFlush()
                                }
                            },
                        )
                    }
                    row(
                        title = stringResource(R.string.entry_step_custom),
                        icon = LunoIcons.Add,
                        enabled = shownSteps.size < EntryMaxSteps,
                        onClick = { state.dialog = EntryEditDialog.StepCustom },
                    )
                    switchRow(
                        title = stringResource(R.string.entry_allow_negative),
                        subtitle = stringResource(R.string.entry_allow_negative_desc),
                        checked = shownAllowNegative,
                        onCheckedChange = {
                            state.allowNegative = it
                            scheduleFlush()
                        },
                    )
                }
            }
            if (shownForm == EntryForm.NUMBER) {
                section(title = stringResource(R.string.entry_target)) {
                    row(
                        title = stringResource(R.string.entry_target_mode),
                        subtitle = stringResource(R.string.entry_target_mode_hint),
                        onClick = {
                            state.targetMode = if (shownTargetMode == EntryTarget.TARGET) {
                                EntryTarget.LOG_ONLY.name
                            } else {
                                EntryTarget.TARGET.name
                            }
                            scheduleFlush()
                        },
                    )
                    if (shownTargetMode == EntryTarget.TARGET) {
                        sliderRow(
                            value = shownDailyTarget.toFloat(),
                            onValueChange = {
                                state.dailyTarget = it.roundToInt().coerceIn(1, EntryMaxDailyTarget).toDouble()
                                scheduleFlush()
                            },
                            text = pluralStringResource(R.plurals.habit_daily_target_summary, shownDailyTarget, shownDailyTarget),
                            valueRange = 1f..EntryMaxDailyTarget.toFloat(),
                            steps = EntryMaxDailyTarget - 2,
                        )
                    }
                }
                section(title = stringResource(R.string.entry_value)) {
                    inputRow(
                        label = stringResource(R.string.entry_unit),
                        value = shownUnit,
                        onValueChange = {
                            state.unit = it
                            scheduleFlush()
                        },
                        placeholder = stringResource(R.string.entry_unit_hint),
                    )
                    row(
                        title = stringResource(R.string.entry_direction),
                        subtitle = stringResource(directionLabelRes(shownDirection)),
                        onClick = {
                            state.direction = when (shownDirection) {
                                EntryGoalDirection.NEUTRAL -> EntryGoalDirection.HIGHER_IS_BETTER
                                EntryGoalDirection.HIGHER_IS_BETTER -> EntryGoalDirection.LOWER_IS_BETTER
                                EntryGoalDirection.LOWER_IS_BETTER -> EntryGoalDirection.NEUTRAL
                            }.name
                            scheduleFlush()
                        },
                    )
                    dropdownRow(
                        title = stringResource(R.string.trend_edit_decimals),
                        options = (0..EntryMaxDecimals).map {
                            stringResource(R.string.trend_edit_decimals_value, it)
                        },
                        selectedIndex = shownDecimals.coerceIn(0, EntryMaxDecimals),
                        onSelect = {
                            state.decimals = it
                            scheduleFlush()
                        },
                    )
                }
            }
            if (shownForm == EntryForm.NUMBER) {
                section(title = stringResource(R.string.trend_edit_fields)) {
                    selectableRow(
                        title = stringResource(R.string.entry_advanced_fields),
                        subtitle = stringResource(R.string.entry_advanced_fields_hint),
                        selected = showFields,
                        onSelectedChange = { showFields = it },
                    )
                    if (showFields) {
                        currentFields.forEach { field ->
                            row(
                                title = field.name.trim().ifEmpty { field.id },
                                subtitle = if (field.isDerived) {
                                    stringResource(R.string.trend_field_derived_summary, field.formula.ifBlank { "—" })
                                } else {
                                    stringResource(R.string.trend_field_measured_summary)
                                },
                                trailing = {
                                    PressIconButton(onClick = {
                                        if (field.isMeasured && currentFields.count { it.isMeasured } <= 1) {
                                            showToast(R.string.trend_field_keep_one)
                                        } else {
                                            state.fields = currentFields.filterNot { it.id == field.id }
                                            scheduleFlush()
                                        }
                                    }) {
                                        Icon(
                                            imageVector = LunoIcons.Delete.vector,
                                            contentDescription = stringResource(R.string.trend_field_delete),
                                        )
                                    }
                                },
                                onClick = { editingField = field },
                            )
                        }
                        row(
                            title = stringResource(R.string.trend_field_add_measured),
                            enabled = currentFields.count { it.isMeasured } < hunoia.luno.config.model.records.EntryMaxMeasuredFields,
                            onClick = {
                                val used = currentFields.map { it.id }.toSet()
                                val id = (1..hunoia.luno.config.model.records.EntryMaxMeasuredFields).map { "f$it" }.firstOrNull { it !in used } ?: "f${currentFields.size + 1}"
                                editingField = EntryField(id = id, kind = EntryFieldKind.MEASURED)
                            },
                        )
                        row(
                            title = stringResource(R.string.trend_field_add_derived),
                            enabled = currentFields.count { it.isDerived } < hunoia.luno.config.model.records.EntryMaxDerivedFields,
                            onClick = {
                                val used = currentFields.map { it.id }.toSet()
                                val id = (1..hunoia.luno.config.model.records.EntryMaxDerivedFields).map { "d$it" }.firstOrNull { it !in used } ?: "d${currentFields.size + 1}"
                                editingField = EntryField(id = id, kind = EntryFieldKind.DERIVED)
                            },
                        )
                    }
                }
            }
            if (shownForm == EntryForm.CHECK || shownForm == EntryForm.STEP) {
                section(title = stringResource(R.string.entry_interval)) {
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
            }
            if (shownForm == EntryForm.NOTE) {
                section(title = stringResource(R.string.entry_tags)) {
                    shownTags.forEach { tag ->
                        row(
                            title = "#$tag",
                            trailing = {
                                PressIconButton(onClick = {
                                    state.tags = shownTags - tag
                                    flushNow()
                                }) {
                                    Icon(
                                        imageVector = LunoIcons.Close.vector,
                                        contentDescription = stringResource(R.string.entry_tag_delete),
                                    )
                                }
                            },
                        )
                    }
                    row(
                        title = stringResource(R.string.entry_tag_add),
                        icon = LunoIcons.Add,
                        enabled = shownTags.size < hunoia.luno.config.model.records.EntryMaxTags,
                        onClick = { state.dialog = EntryEditDialog.Tag },
                    )
                }
            }
            section(title = stringResource(R.string.entry_reminder)) {
                switchRow(
                    title = stringResource(
                        if (shownForm == EntryForm.NOTE || shownForm == EntryForm.NUMBER) {
                            R.string.entry_reminder_enable_quick
                        } else {
                            R.string.entry_reminder_enable
                        },
                    ),
                    checked = shownReminderEnabled,
                    onCheckedChange = { enabled ->
                        state.reminderEnabled = enabled
                        if (enabled && shownReminders.isEmpty()) {
                            state.reminders = listOf(EntryReminderTime())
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
                            onClick = { state.dialog = EntryEditDialog.Time(index) },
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
                    val atMax = shownReminders.size >= EntryMaxReminders
                    row(
                        title = stringResource(R.string.habit_reminder_add),
                        subtitle = if (atMax) stringResource(R.string.habit_reminder_max) else "",
                        icon = LunoIcons.Add,
                        enabled = !atMax,
                        onClick = { state.dialog = EntryEditDialog.Time(null) },
                    )
                    if (shownForm == EntryForm.CHECK || shownForm == EntryForm.STEP || shownTargetMode == EntryTarget.TARGET) {
                        row(
                            title = stringResource(R.string.habit_snooze),
                            subtitle = snoozeDurationLabel(shownSnoozeMinutes),
                            onClick = { state.dialog = EntryEditDialog.Snooze },
                        )
                    }
                }
            }
            section {
                PressTextButton(onClick = { flushNow() }) {
                    Text(stringResource(R.string.entry_save_now))
                }
            }
        }
    }
}

private fun defaultTargetForForm(form: EntryForm): EntryTarget = when (form) {
    EntryForm.CHECK -> EntryTarget.DONE
    EntryForm.STEP -> EntryTarget.TARGET
    EntryForm.NUMBER, EntryForm.NOTE -> EntryTarget.LOG_ONLY
}

private fun formLabelRes(form: EntryForm): Int = when (form) {
    EntryForm.CHECK -> R.string.entry_form_check
    EntryForm.STEP -> R.string.entry_form_step
    EntryForm.NUMBER -> R.string.entry_form_number
    EntryForm.NOTE -> R.string.entry_form_note
}

private fun formDescRes(form: EntryForm): Int = when (form) {
    EntryForm.CHECK -> R.string.entry_form_check_desc
    EntryForm.STEP -> R.string.entry_form_step_desc
    EntryForm.NUMBER -> R.string.entry_form_number_desc
    EntryForm.NOTE -> R.string.entry_form_note_desc
}

internal fun directionLabelRes(direction: EntryGoalDirection): Int = when (direction) {
    EntryGoalDirection.NEUTRAL -> R.string.entry_direction_neutral
    EntryGoalDirection.HIGHER_IS_BETTER -> R.string.entry_direction_higher
    EntryGoalDirection.LOWER_IS_BETTER -> R.string.entry_direction_lower
}

@Composable
private fun EntryTextInputDialog(
    title: String,
    label: String,
    placeholder: String,
    initial: String,
    validate: (String) -> String?,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AnchoredDialog(onDismiss = onDismiss, imeAutoShow = true) { dismiss ->
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoDialogField(
            value = text,
            onValueChange = { text = it },
            label = label,
            placeholder = placeholder,
        )
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                if (validate(text) != null) {
                    dismiss()
                    onDismiss()
                }
            },
            confirmLabel = stringResource(R.string.trend_save),
            confirmEnabled = text.isNotBlank(),
        )
    }
}

private class FlushJobHolder {
    var job: Job? = null
}

internal sealed interface EntryEditDialog {
    data object Delete : EntryEditDialog
    data object Snooze : EntryEditDialog
    data object Color : EntryEditDialog
    data object Tag : EntryEditDialog
    data object StepCustom : EntryEditDialog
    data class Time(val reminderIndex: Int?) : EntryEditDialog
}

@Stable
internal class EntryEditState {
    var createdId by mutableStateOf<String?>(null)
    var createdPersisted by mutableStateOf(false)
    var deleted by mutableStateOf(false)
    var name by mutableStateOf<String?>(null)
    var colorArgb by mutableStateOf<Int?>(null)
    var colorSourceName by mutableStateOf<String?>(null)
    var colorThemeKeyName by mutableStateOf<String?>(null)
    var form by mutableStateOf<String?>(null)
    var targetMode by mutableStateOf<String?>(null)
    var interval by mutableStateOf<Int?>(null)
    var dailyTarget by mutableStateOf<Double?>(null)
    var steps by mutableStateOf<List<Double>?>(null)
    var stepIndex by mutableStateOf<Int?>(null)
    var unit by mutableStateOf<String?>(null)
    var direction by mutableStateOf<String?>(null)
    var decimals by mutableStateOf<Int?>(null)
    var fields by mutableStateOf<List<EntryField>?>(null)
    var allowNegative by mutableStateOf<Boolean?>(null)
    var tags by mutableStateOf<List<String>?>(null)
    var reminderEnabled by mutableStateOf<Boolean?>(null)
    var reminders by mutableStateOf<List<EntryReminderTime>?>(null)
    var snoozeMinutes by mutableStateOf<Int?>(null)
    var dialog by mutableStateOf<EntryEditDialog?>(null)
}

private val EntryEditStateSaver: Saver<EntryEditState, Bundle> = Saver(
    save = { state ->
        Bundle().apply {
            putString("createdId", state.createdId)
            putBoolean("createdPersisted", state.createdPersisted)
            putBoolean("deleted", state.deleted)
            putString("name", state.name)
            putInt("colorArgb", state.colorArgb ?: 0)
            putString("colorSourceName", state.colorSourceName)
            putString("colorThemeKeyName", state.colorThemeKeyName)
            putString("form", state.form)
            putString("targetMode", state.targetMode)
            putInt("interval", state.interval ?: -1)
            putDouble("dailyTarget", state.dailyTarget ?: -1.0)
            putDoubleArray("steps", state.steps?.toDoubleArray())
            putInt("stepIndex", state.stepIndex ?: 0)
            putString("unit", state.unit)
            putString("direction", state.direction)
            putInt("decimals", state.decimals ?: -1)
            putBoolean("allowNegative", state.allowNegative ?: true)
            putStringArrayList("tags", state.tags?.let { ArrayList(it) })
            putString("fields", state.fields?.let { JsonSerializer.globalJson.encodeToString(ListSerializer(EntryField.serializer()), it) })
            putBoolean("reminderEnabled", state.reminderEnabled ?: false)
            putStringArrayList("reminders", state.reminders?.map { "${it.hour}:${it.minute}" }?.let { ArrayList(it) })
            putInt("snoozeMinutes", state.snoozeMinutes ?: -1)
        }
    },
    restore = { bundle ->
        val steps = bundle.getDoubleArray("steps")?.toList()
        val tags = bundle.getStringArrayList("tags")
        val reminders = bundle.getStringArrayList("reminders")?.mapNotNull { s ->
            val parts = s.split(":")
            if (parts.size == 2) EntryReminderTime(parts[0].toIntOrNull() ?: 20, parts[1].toIntOrNull() ?: 0) else null
        }
        val fields = bundle.getString("fields")?.let { json ->
            runCatching {
                JsonSerializer.globalJson.decodeFromString(ListSerializer(EntryField.serializer()), json)
            }.getOrNull()
        }
        EntryEditState().apply {
            createdId = bundle.getString("createdId")
            createdPersisted = bundle.getBoolean("createdPersisted", false)
            deleted = bundle.getBoolean("deleted", false)
            name = bundle.getString("name")
            colorArgb = bundle.getInt("colorArgb", 0).takeIf { it != 0 }
            colorSourceName = bundle.getString("colorSourceName")
            colorThemeKeyName = bundle.getString("colorThemeKeyName")
            form = bundle.getString("form")
            targetMode = bundle.getString("targetMode")
            interval = bundle.getInt("interval", -1).takeIf { it > 0 }
            dailyTarget = bundle.getDouble("dailyTarget", -1.0).takeIf { it >= 0.0 }
            this.steps = steps
            stepIndex = bundle.getInt("stepIndex", 0)
            unit = bundle.getString("unit")
            direction = bundle.getString("direction")
            decimals = bundle.getInt("decimals", -1).takeIf { it >= 0 }
            allowNegative = bundle.getBoolean("allowNegative", true)
            this.tags = tags
            this.fields = fields
            reminderEnabled = bundle.getBoolean("reminderEnabled", false)
            this.reminders = reminders
            snoozeMinutes = bundle.getInt("snoozeMinutes", -1).takeIf { it > 0 }
        }
    },
)
