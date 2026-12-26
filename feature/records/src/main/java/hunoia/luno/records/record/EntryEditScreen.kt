package hunoia.luno.records.record

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryDailyAggregate
import hunoia.luno.config.model.records.EntryDefaultSnoozeMinutes
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryFieldKind
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryFrequencyKind
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.EntryInputMode
import hunoia.luno.config.model.records.EntryMaxDailyTarget
import hunoia.luno.config.model.records.EntryMaxDecimals
import hunoia.luno.config.model.records.EntryMaxDerivedFields
import hunoia.luno.config.model.records.EntryMaxMeasuredFields
import hunoia.luno.config.model.records.EntryMaxReminders
import hunoia.luno.config.model.records.EntryMaxSnoozeMinutes
import hunoia.luno.config.model.records.EntryMaxSteps
import hunoia.luno.config.model.records.EntryMaxValue
import hunoia.luno.config.model.records.EntryMinSnoozeMinutes
import hunoia.luno.config.model.records.EntryReminderTime
import hunoia.luno.config.model.records.EntryStep
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.entryTemplates
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.config.model.records.normalizeReminderTimes
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.records.R
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.habit.HabitTimePickerDialog
import hunoia.luno.records.habit.nextReminderTime
import hunoia.luno.records.ui.SnoozeDurationDialog
import hunoia.luno.records.ui.snoozeDurationLabel
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditPageGuard
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.component.sheet.toArgb
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch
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
 * **显式保存草稿**：字段改动只更新本地草稿，不自动写盘；底栏「保存」校验名称后落盘并返回，
 * 新建只在保存时创建，编辑只提交一次；有未保存改动时返回会确认是否放弃修改。
 *
 * 第一期底层仍分别落在旧习惯 / 旧趋势域（迁移后切换到 [EntryCenter] 的 Room 事件）。
 */
private const val ENTRY_NEW_DRAFT_ID = "__new_entry_draft__"

@Composable
fun EntryEditScreen(
    entryId: String?,
    onBack: () -> Unit,
) {
    val liveConfig by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val scope = rememberCoroutineScope()
    val state = rememberSaveable(entryId, saver = EntryEditStateSaver) { EntryEditState() }
    val isNew = entryId == null
    val baseEntry = entryId?.let { liveConfig.entryById(it) }
    var saving by remember { mutableStateOf(false) }

    val shownName = state.name ?: baseEntry?.name.orEmpty()
    val shownColorSpec = ColorSpec(
        source = state.colorSourceName?.let { ColorSource.valueOf(it) }
            ?: baseEntry?.colorSource ?: Entry().colorSource,
        themeKey = state.colorThemeKeyName?.let { ThemeColorKey.valueOf(it) }
            ?: baseEntry?.colorThemeKey ?: ThemeColorKey.Primary,
        customColor = state.colorArgb ?: baseEntry?.color ?: Entry().color,
    )
    val shownForm = state.form?.let { EntryForm.valueOf(it) } ?: baseEntry?.form ?: EntryForm.CHECK
    val shownInterval = state.interval ?: baseEntry?.interval ?: 1
    val shownFrequencyKind = state.frequencyKind?.let { EntryFrequencyKind.valueOf(it) }
        ?: baseEntry?.frequencyKind ?: EntryFrequencyKind.INTERVAL
    val shownTimesPerWeek = state.timesPerWeek ?: baseEntry?.timesPerWeek ?: 3
    val shownWeekdays = (state.weekdays ?: baseEntry?.weekdays?.toList() ?: listOf(1))
        .filter { it in 1..7 }
        .toSet()
        .ifEmpty { setOf(1) }
    // 录入方式由步长档位派生：null = 未改（沿用原记录项），空 = 直接录入，非空 = 步进。
    val shownInputMode = state.steps?.let {
        if (it.isEmpty()) EntryInputMode.Direct else EntryInputMode.Step
    } ?: baseEntry?.inputMode ?: EntryInputMode.Direct
    val shownTargetMode = state.targetMode?.let { EntryTarget.valueOf(it) }
        ?: baseEntry?.target ?: defaultTargetFor(shownForm, shownInputMode)
    val shownDailyTarget = state.dailyTarget?.toInt()
        ?: baseEntry?.dailyTarget?.toInt()?.coerceAtLeast(1)
        ?: 1
    // 计数数量目标的 Double 值（打卡仍用上面的整数 shownDailyTarget 走滑杆 / 每日 N 次）。
    val shownDailyTargetValue = state.dailyTarget ?: baseEntry?.dailyTarget?.coerceAtLeast(1e-9) ?: 1.0
    val shownSteps = state.steps
        ?: baseEntry?.safeSteps?.map { it.step }?.ifEmpty { null }
        ?: listOf(1.0)
    val shownUnit = state.unit ?: baseEntry?.unit.orEmpty()
    val countTargetSummary = formatTargetInput(shownDailyTargetValue) + shownUnit
    val shownAllowNegative = state.allowNegative ?: baseEntry?.allowNegative ?: true
    val shownTags = state.tags ?: baseEntry?.tags ?: emptyList()
    val shownReminderEnabled = state.reminderEnabled ?: baseEntry?.reminderEnabled ?: false
    val shownReminders = normalizeReminderTimes(state.reminders ?: baseEntry?.reminders ?: emptyList())
    val shownSnoozeMinutes = state.snoozeMinutes ?: baseEntry?.snoozeMinutes ?: EntryDefaultSnoozeMinutes
    val shownDirection = state.direction?.let { EntryGoalDirection.valueOf(it) }
        ?: baseEntry?.goalDirection ?: EntryGoalDirection.NEUTRAL
    val shownDecimals = state.decimals ?: baseEntry?.decimals ?: 1
    val shownArchived = state.archived ?: baseEntry?.archived ?: false
    var editingField by remember { mutableStateOf<EntryField?>(null) }
    var showFields by remember { mutableStateOf(false) }
    val currentFields: List<EntryField> = state.fields
        ?: baseEntry?.fields?.ifEmpty { null }
        ?: listOf(EntryField(id = "f1", name = shownName))

    fun buildEntry(seed: Entry): Entry {
        val colorSpec = ColorSpec(
            source = state.colorSourceName?.let { ColorSource.valueOf(it) } ?: seed.colorSource,
            themeKey = state.colorThemeKeyName?.let { ThemeColorKey.valueOf(it) } ?: seed.colorThemeKey,
            customColor = state.colorArgb ?: seed.color,
        )
        val form = state.form?.let { EntryForm.valueOf(it) } ?: seed.form
        val inputMode = state.steps?.let {
            if (it.isEmpty()) EntryInputMode.Direct else EntryInputMode.Step
        } ?: seed.inputMode
        val target = state.targetMode?.let { EntryTarget.valueOf(it) } ?: seed.target
        val dailyTarget = state.dailyTarget ?: seed.dailyTarget.coerceAtLeast(1.0)
        val steps = state.steps ?: seed.safeSteps.map { it.step }.ifEmpty { listOf(1.0) }
        val fields = state.fields ?: seed.fields
        val reminderEnabled = state.reminderEnabled ?: seed.reminderEnabled
        return seed.copy(
            name = (state.name ?: seed.name).trim(),
            color = if (colorSpec.source == ColorSource.Custom) colorSpec.customColor else 0,
            colorSource = colorSpec.source,
            colorThemeKey = colorSpec.themeKey,
            form = form,
            target = target,
            interval = (state.interval ?: seed.interval).coerceIn(1, 30),
            frequencyKind = state.frequencyKind?.let { EntryFrequencyKind.valueOf(it) } ?: seed.frequencyKind,
            timesPerWeek = (state.timesPerWeek ?: seed.timesPerWeek).coerceIn(1, 7),
            weekdays = (state.weekdays?.takeIf { it.isNotEmpty() } ?: seed.weekdays.toList())
                .filter { it in 1..7 }
                .toSet(),
            dailyTarget = when (target) {
                // 打卡「每日 N 次」是次数（≤20）；计数的 TARGET 是数值目标（≤EntryMaxValue，可带小数）。
                EntryTarget.TARGET ->
                    if (form == EntryForm.CHECK) {
                        dailyTarget.coerceIn(1.0, EntryMaxDailyTarget.toDouble())
                    } else {
                        dailyTarget.coerceIn(1e-9, EntryMaxValue)
                    }

                EntryTarget.DONE -> 1.0

                EntryTarget.LOG_ONLY -> 0.0
            },
            steps = if (form == EntryForm.COUNT && inputMode == EntryInputMode.Step) {
                steps.map { EntryStep(it) }
            } else {
                emptyList()
            },
            stepIndex = if (form == EntryForm.COUNT && inputMode == EntryInputMode.Step) {
                (state.stepIndex ?: seed.stepIndex).coerceIn(0, (steps.size - 1).coerceAtLeast(0))
            } else {
                0
            },
            unit = (state.unit ?: seed.unit).trim(),
            decimals = state.decimals ?: seed.decimals,
            // 目标方向只对计数项有意义（打卡只有「做了 / 没做」）。
            goalDirection = if (form == EntryForm.COUNT) {
                state.direction?.let { EntryGoalDirection.valueOf(it) } ?: seed.goalDirection
            } else {
                EntryGoalDirection.NEUTRAL
            },
            allowNegative = state.allowNegative ?: seed.allowNegative,
            fields = if (form == EntryForm.COUNT) fields else emptyList(),
            tags = state.tags ?: seed.tags,
            reminderEnabled = reminderEnabled,
            reminders = if (reminderEnabled) {
                normalizeReminderTimes(state.reminders ?: seed.reminders)
            } else {
                seed.reminders
            },
            snoozeMinutes = (state.snoozeMinutes ?: seed.snoozeMinutes)
                .coerceIn(EntryMinSnoozeMinutes, EntryMaxSnoozeMinutes),
            archived = state.archived ?: seed.archived,
            dailyAggregate = state.dailyAggregate?.let { EntryDailyAggregate.valueOf(it) } ?: seed.dailyAggregate,
        ).normalized()
    }

    val baseline = baseEntry ?: Entry(
        id = entryId ?: ENTRY_NEW_DRAFT_ID,
        createdAt = 0L,
    )
    val dirty = buildEntry(baseline) != baseline

    fun save() {
        if (saving) return
        val name = (state.name ?: baseEntry?.name).orEmpty().trim()
        if (name.isEmpty()) {
            showToast(R.string.entry_name_required)
            return
        }
        saving = true
        scope.launch {
            try {
                val seed = if (entryId == null) {
                    Entry(
                        id = UUID.randomUUID().toString(),
                        createdAt = System.currentTimeMillis(),
                    )
                } else {
                    val latest = runCatching { EntryCenter.getConfig() }.getOrNull()
                    val current = if (latest != null) {
                        latest.entryById(entryId)
                    } else {
                        baseEntry
                    }
                    if (current == null) {
                        showToast(R.string.entry_missing)
                        onBack()
                        return@launch
                    }
                    current
                }
                val entry = buildEntry(seed)
                if (entryId == null || entry != seed) EntryCenter.upsertEntry(entry)
                onBack()
            } finally {
                saving = false
            }
        }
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
    }

    val editGuard = rememberEditPageGuard(
        dirty = dirty,
        enabled = !saving,
        onBack = onBack,
    )

    val scheme = MaterialTheme.colorScheme

    LunoPage(
        title = stringResource(
            if (isNew) R.string.entry_create_title else R.string.entry_edit_title,
        ),
        onBack = editGuard.guardedBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = ::save,
                    icon = LunoIcons.Save,
                    contentDescription = stringResource(R.string.entry_save_now),
                    contentColor = MaterialTheme.colorScheme.primary,
                    enabled = !saving,
                )
            }
        },
        actions = {
            if (baseEntry != null) {
                PressIconButton(
                    onClick = { if (!saving) state.dialog = EntryEditDialog.Delete },
                ) {
                    Icon(
                        imageVector = LunoIcons.Delete.vector,
                        contentDescription = stringResource(R.string.entry_delete),
                    )
                }
            }
        },
        dialogs = {
            EditDiscardDialog(editGuard)
            if (state.dialog == EntryEditDialog.Delete) {
                if (baseEntry != null) {
                    ConfirmDialog(
                        title = stringResource(R.string.entry_delete),
                        text = stringResource(R.string.entry_delete_confirm),
                        destructive = true,
                        onDismissRequest = { state.dialog = null },
                        onConfirm = {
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
                    initialWeekdays = initial.weekdays,
                    onDismiss = { state.dialog = null },
                    onConfirm = { hour, minute, weekdays ->
                        val index = dialog.reminderIndex
                        val updated = if (index != null && index in shownReminders.indices) {
                            shownReminders.toMutableList().also {
                                it[index] = EntryReminderTime(hour, minute, weekdays)
                            }
                        } else {
                            shownReminders + EntryReminderTime(hour, minute, weekdays)
                        }
                        state.reminders = normalizeReminderTimes(updated)
                        state.dialog = null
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
                            step.toString()
                        }
                    },
                    onDismiss = { state.dialog = null },
                )
            }
            if (dialog == EntryEditDialog.Weekdays) {
                EntryWeekdaysDialog(
                    initial = shownWeekdays,
                    onDismiss = { state.dialog = null },
                    onConfirm = { selected ->
                        state.frequencyKind = EntryFrequencyKind.WEEKDAYS.name
                        state.weekdays = selected.sorted()
                        state.dialog = null
                    },
                )
            }
            if (dialog == EntryEditDialog.Template) {
                EntryPickerDialog(
                    entries = entryTemplates.map { template ->
                        template.entry.copy(name = stringResource(templateNameRes(template.key)))
                    },
                    titleRes = R.string.entry_template_pick_title,
                    onSelect = { picked ->
                        state.name = picked.name
                        state.form = picked.form.name
                        state.targetMode = picked.target.name
                        state.dailyTarget = picked.dailyTarget
                        state.steps = if (picked.form == EntryForm.COUNT) picked.safeSteps.map { it.step } else emptyList()
                        state.stepIndex = 0
                        state.unit = picked.unit
                        state.decimals = picked.decimals
                        state.direction = picked.goalDirection.name
                        state.allowNegative = picked.allowNegative
                        state.interval = picked.interval
                        state.frequencyKind = picked.frequencyKind.name
                        state.timesPerWeek = picked.timesPerWeek
                        state.weekdays = picked.weekdays.toList().ifEmpty { listOf(1) }
                        state.dailyAggregate = picked.dailyAggregate.name
                        state.dialog = null
                    },
                    onDismiss = { state.dialog = null },
                )
            }
            if (dialog == EntryEditDialog.CountTarget) {
                EntryTextInputDialog(
                    title = stringResource(R.string.entry_target_value),
                    label = stringResource(R.string.entry_target_value),
                    placeholder = "8",
                    initial = formatTargetInput(state.dailyTarget ?: shownDailyTargetValue),
                    validate = { raw ->
                        val value = parsePositiveTarget(raw)
                        if (value == null) {
                            showToast(R.string.entry_target_invalid)
                            null
                        } else {
                            state.dailyTarget = value
                            formatTargetInput(value)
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
                        hunoia.luno.clipboard.ClipboardCenter.writeTextImmediate(hex, hunoia.luno.clipboard.ClipboardCenter.COLOR_LABEL)
                    },
                    initialSelection = shownColorSpec.toInitialSelection(scheme),
                    onColorSelected = { selection ->
                        val colorSpec = selection.toColorSpec()
                        state.colorArgb = selection.toArgb(scheme)
                        state.colorSourceName = colorSpec.source.name
                        state.colorThemeKeyName = colorSpec.themeKey.name
                        state.dialog = null
                    },
                )
            }
        },
    ) {
        column(bottomContentPadding = ContentBottom) {
            if (isNew) {
                section {
                    row(
                        title = stringResource(R.string.entry_template),
                        subtitle = stringResource(R.string.entry_template_desc),
                        onClick = { state.dialog = EntryEditDialog.Template },
                    )
                }
            }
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
                                val mode = if (form == EntryForm.COUNT) shownInputMode else EntryInputMode.Direct
                                state.targetMode = defaultTargetFor(form, mode).name
                                state.dailyTarget = if (form == EntryForm.COUNT && mode == EntryInputMode.Step) {
                                    shownDailyTarget.coerceAtLeast(8).toDouble()
                                } else {
                                    null
                                }
                                state.steps = when {
                                    form != EntryForm.COUNT -> null
                                    mode == EntryInputMode.Step -> shownSteps.ifEmpty { listOf(1.0) }
                                    else -> emptyList()
                                }
                                state.stepIndex = 0
                            }
                        },
                    )
                }
            }
            if (baseEntry != null) {
                section {
                    row(
                        title = stringResource(
                            if (shownArchived) R.string.entry_unarchive else R.string.entry_archive,
                        ),
                        subtitle = stringResource(R.string.entry_archive_desc),
                        onClick = { state.archived = !shownArchived },
                    )
                }
            }
            section {
                inputRow(
                    label = stringResource(R.string.entry_name),
                    value = shownName,
                    onValueChange = { value ->
                        state.name = value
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
            if (shownForm == EntryForm.CHECK) {
                // 打卡可以「完成即止」（一次点击）或「每日 N 次」（分几次做完，达标才算今天做到）。
                section(title = stringResource(R.string.entry_target)) {
                    selectableRow(
                        title = stringResource(R.string.entry_target_done),
                        subtitle = stringResource(R.string.entry_target_done_desc),
                        selected = shownTargetMode == EntryTarget.DONE,
                        singleSelect = true,
                        onSelectedChange = {
                            if (shownTargetMode != EntryTarget.DONE) {
                                state.targetMode = EntryTarget.DONE.name
                                state.dailyTarget = null
                            }
                        },
                    )
                    selectableRow(
                        title = stringResource(R.string.entry_target_times),
                        subtitle = stringResource(R.string.entry_target_times_desc),
                        selected = shownTargetMode == EntryTarget.TARGET,
                        singleSelect = true,
                        onSelectedChange = {
                            if (shownTargetMode != EntryTarget.TARGET) {
                                state.targetMode = EntryTarget.TARGET.name
                                state.dailyTarget = shownDailyTarget.coerceAtLeast(3).toDouble()
                            }
                        },
                    )
                    if (shownTargetMode == EntryTarget.TARGET) {
                        sliderRow(
                            value = shownDailyTarget.toFloat(),
                            onValueChange = {
                                state.dailyTarget = it.roundToInt().coerceIn(1, EntryMaxDailyTarget).toDouble()
                            },
                            text = pluralStringResource(R.plurals.habit_daily_target_summary, shownDailyTarget, shownDailyTarget),
                            valueRange = 1f..EntryMaxDailyTarget.toFloat(),
                            steps = EntryMaxDailyTarget - 2,
                        )
                    }
                }
            }
            if (shownForm == EntryForm.COUNT) {
                section(title = stringResource(R.string.entry_input_mode)) {
                    EntryInputMode.entries.forEach { mode ->
                        selectableRow(
                            title = stringResource(inputModeLabelRes(mode)),
                            subtitle = stringResource(inputModeDescRes(mode)),
                            selected = mode == shownInputMode,
                            singleSelect = true,
                            onSelectedChange = {
                                if (mode != shownInputMode) {
                                    state.targetMode = defaultTargetFor(EntryForm.COUNT, mode).name
                                    state.dailyTarget = if (mode == EntryInputMode.Step) {
                                        shownDailyTarget.coerceAtLeast(8).toDouble()
                                    } else {
                                        null
                                    }
                                    // 步长档位即录入方式：空 = 直接录入，非空 = 步进。
                                    state.steps = if (mode == EntryInputMode.Step) {
                                        shownSteps.ifEmpty { listOf(1.0) }
                                    } else {
                                        emptyList()
                                    }
                                    state.stepIndex = 0
                                }
                            },
                        )
                    }
                }
            }
            if (shownForm == EntryForm.COUNT && shownInputMode == EntryInputMode.Step) {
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
                        },
                    )
                    if (shownTargetMode == EntryTarget.TARGET) {
                        row(
                            title = stringResource(R.string.entry_target_value),
                            subtitle = countTargetSummary,
                            onClick = { state.dialog = EntryEditDialog.CountTarget },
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
                        },
                    )
                }
            }
            if (shownForm == EntryForm.COUNT && shownInputMode == EntryInputMode.Direct) {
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
                        },
                    )
                    if (shownTargetMode == EntryTarget.TARGET) {
                        row(
                            title = stringResource(R.string.entry_target_value),
                            subtitle = countTargetSummary,
                            onClick = { state.dialog = EntryEditDialog.CountTarget },
                        )
                    }
                }
                section(title = stringResource(R.string.entry_value)) {
                    inputRow(
                        label = stringResource(R.string.entry_unit),
                        value = shownUnit,
                        onValueChange = {
                            state.unit = it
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
                        },
                    )
                }
            }
            if (shownForm == EntryForm.COUNT && shownInputMode == EntryInputMode.Direct) {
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
            if (shownForm == EntryForm.CHECK || shownForm == EntryForm.COUNT) {
                section(title = stringResource(R.string.entry_interval)) {
                    EntryFrequencyKind.entries.forEach { kind ->
                        selectableRow(
                            title = stringResource(entryFrequencyLabelRes(kind)),
                            subtitle = stringResource(entryFrequencyDescRes(kind)),
                            selected = kind == shownFrequencyKind,
                            singleSelect = true,
                            onSelectedChange = {
                                if (kind != shownFrequencyKind) {
                                    state.frequencyKind = kind.name
                                    if (kind == EntryFrequencyKind.WEEKDAYS && (state.weekdays ?: baseEntry?.weekdays?.toList()).isNullOrEmpty()) {
                                        state.weekdays = listOf(1)
                                    }
                                }
                            },
                        )
                    }
                    when (shownFrequencyKind) {
                        EntryFrequencyKind.INTERVAL -> sliderRow(
                            value = shownInterval.toFloat(),
                            onValueChange = {
                                state.interval = it.roundToInt().coerceIn(1, 30)
                            },
                            text = pluralStringResource(R.plurals.habit_interval_summary, shownInterval, shownInterval),
                            valueRange = 1f..30f,
                            steps = 28,
                        )

                        EntryFrequencyKind.WEEKLY -> sliderRow(
                            value = shownTimesPerWeek.toFloat(),
                            onValueChange = {
                                state.frequencyKind = EntryFrequencyKind.WEEKLY.name
                                state.timesPerWeek = it.roundToInt().coerceIn(1, 7)
                            },
                            text = pluralStringResource(R.plurals.habit_weekly_summary, shownTimesPerWeek, shownTimesPerWeek),
                            valueRange = 1f..7f,
                            steps = 5,
                        )

                        EntryFrequencyKind.WEEKDAYS -> row(
                            title = stringResource(R.string.entry_weekdays),
                            subtitle = weekdaySummary(shownWeekdays),
                            onClick = { state.dialog = EntryEditDialog.Weekdays },
                        )
                    }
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
                        if (shownForm == EntryForm.NOTE || shownForm == EntryForm.COUNT) {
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
                    },
                )
                if (shownReminderEnabled) {
                    val weekdayLabels = stringArrayResource(R.array.habit_weekdays)
                    shownReminders.forEachIndexed { index, reminder ->
                        row(
                            title = stringResource(R.string.habit_reminder_time),
                            subtitle = stringResource(
                                R.string.habit_reminder_time_value,
                                reminder.hour,
                                reminder.minute,
                            ) + " · " + if (reminder.weekdays.isEmpty()) {
                                stringResource(R.string.habit_reminder_every_day)
                            } else {
                                reminder.weekdays.sorted().joinToString(", ") { day ->
                                    weekdayLabels.getOrElse(day - 1) { day.toString() }
                                }
                            },
                            onClick = { state.dialog = EntryEditDialog.Time(index) },
                            trailing = {
                                PressIconButton(
                                    onClick = {
                                        state.reminders = normalizeReminderTimes(
                                            shownReminders.filterIndexed { i, _ -> i != index },
                                        )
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
                    if (shownForm == EntryForm.CHECK || shownForm == EntryForm.COUNT || shownTargetMode == EntryTarget.TARGET) {
                        row(
                            title = stringResource(R.string.habit_snooze),
                            subtitle = snoozeDurationLabel(shownSnoozeMinutes),
                            onClick = { state.dialog = EntryEditDialog.Snooze },
                        )
                    }
                }
            }
        }
    }
}

/** 计数数量目标输入框的文本：整数不带 .0，否则原样（保留小数）。 */
private fun formatTargetInput(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** 解析数量目标文本：逗号归一，须为有限正数，且不超过 [EntryMaxValue]。 */
private fun parsePositiveTarget(text: String): Double? {
    val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    if (!value.isFinite() || value <= 0.0) return null
    return value.coerceAtMost(EntryMaxValue)
}

/** 新建 / 切换时的默认完成判定：步进默认有目标，直接录入默认只记录。 */
private fun defaultTargetFor(form: EntryForm, inputMode: EntryInputMode): EntryTarget = when (form) {
    EntryForm.CHECK -> EntryTarget.DONE
    EntryForm.COUNT -> if (inputMode == EntryInputMode.Step) EntryTarget.TARGET else EntryTarget.LOG_ONLY
    EntryForm.NOTE -> EntryTarget.LOG_ONLY
}

private fun formLabelRes(form: EntryForm): Int = when (form) {
    EntryForm.CHECK -> R.string.entry_form_check
    EntryForm.COUNT -> R.string.entry_form_count
    EntryForm.NOTE -> R.string.entry_form_note
}

private fun formDescRes(form: EntryForm): Int = when (form) {
    EntryForm.CHECK -> R.string.entry_form_check_desc
    EntryForm.COUNT -> R.string.entry_form_count_desc
    EntryForm.NOTE -> R.string.entry_form_note_desc
}

private fun inputModeLabelRes(mode: EntryInputMode): Int = when (mode) {
    EntryInputMode.Direct -> R.string.entry_input_direct
    EntryInputMode.Step -> R.string.entry_input_step
}

private fun inputModeDescRes(mode: EntryInputMode): Int = when (mode) {
    EntryInputMode.Direct -> R.string.entry_input_direct_desc
    EntryInputMode.Step -> R.string.entry_input_step_desc
}

/** 模板展示名（按 key 走本地化字符串；未知 key 回退到模板自带名称）。 */
@Composable
private fun templateNameRes(key: String): Int = when (key) {
    "water" -> R.string.entry_template_water
    "wake" -> R.string.entry_template_wake
    "reading" -> R.string.entry_template_reading
    "weight" -> R.string.entry_template_weight
    "coffee" -> R.string.entry_template_coffee
    else -> R.string.entry_template
}

private fun entryFrequencyLabelRes(kind: EntryFrequencyKind): Int = when (kind) {
    EntryFrequencyKind.INTERVAL -> R.string.entry_frequency_interval
    EntryFrequencyKind.WEEKLY -> R.string.entry_frequency_weekly
    EntryFrequencyKind.WEEKDAYS -> R.string.entry_frequency_weekdays
}

private fun entryFrequencyDescRes(kind: EntryFrequencyKind): Int = when (kind) {
    EntryFrequencyKind.INTERVAL -> R.string.entry_frequency_interval_desc
    EntryFrequencyKind.WEEKLY -> R.string.entry_frequency_weekly_desc
    EntryFrequencyKind.WEEKDAYS -> R.string.entry_frequency_weekdays_desc
}

@Composable
private fun weekdaySummary(days: Set<Int>): String {
    val labels = stringArrayResource(R.array.habit_weekdays)
    return days.sorted().joinToString(", ") { day -> labels.getOrElse(day - 1) { day.toString() } }
}

/** 打卡星期选择弹窗：1=周一…7=周日；至少保留一天。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryWeekdaysDialog(
    initial: Set<Int>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Int>) -> Unit,
) {
    var selected by remember(initial) { mutableStateOf(initial) }
    val labels = stringArrayResource(R.array.habit_weekdays)
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.entry_weekdays_dialog_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TileInnerPadding),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            (1..7).forEach { day ->
                PressFilterChip(
                    selected = day in selected,
                    onClick = {
                        val next = if (day in selected) selected - day else selected + day
                        if (next.isNotEmpty()) selected = next
                    },
                    label = { Text(labels.getOrElse(day - 1) { day.toString() }) },
                )
            }
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(selected)
                dismiss()
            },
            confirmLabel = stringResource(R.string.trend_save),
        )
    }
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
    val focusRequester = remember { FocusRequester() }
    AnchoredDialog(onDismiss = onDismiss, imeAutoShow = true) { dismiss ->
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // 窗口拿到焦点后再请求焦点，键盘由 AnchoredDialog 内置的 ShowImeOnOpen 拉起。
        FocusWhenWindowReady(focusRequester)
        LunoDialogField(
            value = text,
            onValueChange = { text = it },
            label = label,
            placeholder = placeholder,
            focusRequester = focusRequester,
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

internal sealed interface EntryEditDialog {
    data object Weekdays : EntryEditDialog
    data object Template : EntryEditDialog
    data object Delete : EntryEditDialog
    data object Snooze : EntryEditDialog
    data object Color : EntryEditDialog
    data object Tag : EntryEditDialog
    data object StepCustom : EntryEditDialog
    data object CountTarget : EntryEditDialog
    data class Time(val reminderIndex: Int?) : EntryEditDialog
}

@Stable
internal class EntryEditState {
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
    var archived by mutableStateOf<Boolean?>(null)
    var dailyAggregate by mutableStateOf<String?>(null)
    var frequencyKind by mutableStateOf<String?>(null)
    var timesPerWeek by mutableStateOf<Int?>(null)
    var weekdays by mutableStateOf<List<Int>?>(null)
    var dialog by mutableStateOf<EntryEditDialog?>(null)
}

private val EntryEditStateSaver: Saver<EntryEditState, Bundle> = Saver(
    save = { state ->
        Bundle().apply {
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
            putStringArrayList(
                "reminders",
                state.reminders?.map { "${it.hour}:${it.minute}:${it.weekdays.sorted().joinToString(",")}" }?.let { ArrayList(it) },
            )
            putInt("snoozeMinutes", state.snoozeMinutes ?: -1)
            putBoolean("archivedSet", state.archived != null)
            putBoolean("archived", state.archived ?: false)
            putString("dailyAggregate", state.dailyAggregate)
            putString("frequencyKind", state.frequencyKind)
            putInt("timesPerWeek", state.timesPerWeek ?: -1)
            putStringArrayList("weekdays", state.weekdays?.map { it.toString() }?.let { ArrayList(it) })
        }
    },
    restore = { bundle ->
        val steps = bundle.getDoubleArray("steps")?.toList()
        val tags = bundle.getStringArrayList("tags")
        val reminders = bundle.getStringArrayList("reminders")?.mapNotNull { s ->
            val parts = s.split(":")
            if (parts.size >= 2) {
                val weekdays = parts.getOrNull(2).orEmpty().split(",")
                    .mapNotNull { it.toIntOrNull() }
                    .filterTo(LinkedHashSet()) { it in 1..7 }
                EntryReminderTime(parts[0].toIntOrNull() ?: 20, parts[1].toIntOrNull() ?: 0, weekdays)
            } else {
                null
            }
        }
        val fields = bundle.getString("fields")?.let { json ->
            runCatching {
                JsonSerializer.globalJson.decodeFromString(ListSerializer(EntryField.serializer()), json)
            }.getOrNull()
        }
        EntryEditState().apply {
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
            archived = if (bundle.getBoolean("archivedSet", false)) bundle.getBoolean("archived", false) else null
            dailyAggregate = bundle.getString("dailyAggregate")
            frequencyKind = bundle.getString("frequencyKind")
            timesPerWeek = bundle.getInt("timesPerWeek", -1).takeIf { it > 0 }
            weekdays = bundle.getStringArrayList("weekdays")?.mapNotNull { it.toIntOrNull() }
        }
    },
)
