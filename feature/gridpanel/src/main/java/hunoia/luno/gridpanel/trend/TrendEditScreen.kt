package hunoia.luno.gridpanel.trend

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.TrendField
import hunoia.luno.config.model.TrendFieldKind
import hunoia.luno.config.model.TrendGoalDirection
import hunoia.luno.config.model.TrendMaxDecimals
import hunoia.luno.config.model.TrendMaxDerivedFields
import hunoia.luno.config.model.TrendMaxMeasuredFields
import hunoia.luno.config.model.TrendMetric
import hunoia.luno.config.model.checkTrendFormula
import hunoia.luno.domain.gridpanel.TrendCenter
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.TopBarActionGroup
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch

/** 默认自定义色：与 [TrendMetric] 默认一致，避免新建时颜色为空。 */
private const val DefaultMetricColor = 0xFF4CAF50.toInt()

/**
 * 新建 / 编辑趋势指标。
 *
 * 字段是 v2 的核心：测量字段直接录入，派生字段由 `{f1}-{f2}` 公式算出。
 * 单位/小数位作用于指标内全部字段；不同量纲请拆指标，在对比页比较。
 */
@Composable
fun TrendEditScreen(
    metricId: String?,
    onBack: () -> Unit,
) {
    val configOrNull by TrendCenter.trendConfig.collectAsStateWithLifecycle(initialValue = null)
    val config = configOrNull
    if (config == null) {
        LunoPage(
            title = stringResource(R.string.trend_edit_title),
            onBack = onBack,
        ) {
            column {}
        }
        return
    }
    val metric = metricId?.takeIf { it.isNotBlank() }?.let { config.metricById(it) }
    if (!metricId.isNullOrBlank() && metric == null) {
        LunoPage(
            title = stringResource(R.string.trend_edit_title),
            onBack = onBack,
        ) {
            column {
                block { EmptyState(message = stringResource(R.string.trend_metric_missing)) }
            }
        }
        return
    }
    TrendEditForm(metric = metric, onBack = onBack)
}

@Composable
private fun TrendEditForm(
    metric: TrendMetric?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var name by remember(metric?.id) { mutableStateOf(metric?.name.orEmpty()) }
    var category by remember(metric?.id) { mutableStateOf(metric?.category.orEmpty()) }
    var unit by remember(metric?.id) { mutableStateOf(metric?.unit.orEmpty()) }
    var decimals by remember(metric?.id) { mutableIntStateOf(metric?.safeDecimals ?: 1) }
    var colorSpec by remember(metric?.id) {
        mutableStateOf(
            metric?.colorSpec ?: ColorSpec(
                source = ColorSource.Custom,
                themeKey = ThemeColorKey.Primary,
                customColor = DefaultMetricColor,
            ),
        )
    }
    var fields by remember(metric?.id) {
        mutableStateOf(
            metric?.fields?.takeIf { it.isNotEmpty() }
                ?: listOf(TrendField(id = "f1", name = "", kind = TrendFieldKind.MEASURED)),
        )
    }
    var reminderEnabled by remember(metric?.id) { mutableStateOf(metric?.reminderEnabled ?: false) }
    var reminderHour by remember(metric?.id) { mutableIntStateOf(metric?.reminderHour ?: 8) }
    var reminderMinute by remember(metric?.id) { mutableIntStateOf(metric?.reminderMinute ?: 0) }
    val createdAt = remember(metric?.id) { metric?.createdAt ?: System.currentTimeMillis() }
    var editingFieldId by remember { mutableStateOf<String?>(null) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var fieldToDelete by remember { mutableStateOf<TrendField?>(null) }

    fun nextMeasuredId(): String {
        val used = fields.map { it.id }.toSet()
        return (1..TrendMaxMeasuredFields).map { "f$it" }.firstOrNull { it !in used } ?: "f${fields.size + 1}"
    }

    fun nextDerivedId(): String {
        val used = fields.map { it.id }.toSet()
        return (1..TrendMaxDerivedFields).map { "d$it" }.firstOrNull { it !in used } ?: "d${fields.size + 1}"
    }

    fun updateField(next: TrendField) {
        fields = fields.map { if (it.id == next.id) next else it }
    }

    fun removeField(field: TrendField) {
        if (field.isMeasured && fields.count { it.isMeasured } <= 1) {
            showToast(R.string.trend_field_keep_one)
            return
        }
        fieldToDelete = field
    }

    fun save() {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            showToast(R.string.trend_edit_name_required)
            return
        }
        val measured = fields.filter { it.isMeasured }
        val derived = fields.filter { it.isDerived }
        if (measured.isEmpty()) {
            showToast(R.string.trend_field_keep_one)
            return
        }
        if (measured.size > TrendMaxMeasuredFields || derived.size > TrendMaxDerivedFields) {
            showToast(R.string.trend_field_too_many)
            return
        }
        val measuredIds = measured.map { it.id }
        derived.forEach { field ->
            if (field.formula.isBlank() || checkTrendFormula(field.formula, measuredIds) != null) {
                showToast(R.string.trend_edit_formula_syntax)
                return
            }
        }
        val base = metric ?: TrendMetric(createdAt = createdAt)
        val updated = base.copy(
            name = trimmedName,
            category = category.trim(),
            unit = unit.trim(),
            decimals = decimals.coerceIn(0, TrendMaxDecimals),
            colorSource = colorSpec.source,
            colorThemeKey = colorSpec.themeKey,
            color = colorSpec.customColor,
            fields = fields,
            reminderEnabled = reminderEnabled,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            legacyValueNames = emptyList(),
            legacyFormula = "",
            legacyTarget = null,
            legacyGoalDirection = TrendGoalDirection.NEUTRAL,
        )
        scope.launch {
            if (metric == null) TrendCenter.addMetric(updated) else TrendCenter.updateMetric(updated)
            onBack()
        }
    }

    val editingField = editingFieldId?.let { id -> fields.firstOrNull { it.id == id } }

    LunoPage(
        title = stringResource(
            if (metric == null) R.string.trend_create_title else R.string.trend_edit_title,
        ),
        onBack = onBack,
        groupActions = false,
        actions = {
            if (metric != null) {
                TopBarActionGroup {
                    PressIconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.trend_delete),
                        )
                    }
                }
            }
            PressTextButton(onClick = ::save) {
                Text(stringResource(R.string.trend_save))
            }
        },
        dialogs = {
            if (showDeleteConfirm && metric != null) {
                ConfirmDialog(
                    title = stringResource(R.string.trend_delete_confirm_title),
                    text = stringResource(R.string.trend_delete_confirm_text, metric.name),
                    confirmLabel = stringResource(R.string.trend_delete),
                    destructive = true,
                    onDismissRequest = { showDeleteConfirm = false },
                    onConfirm = {
                        showDeleteConfirm = false
                        scope.launch {
                            TrendCenter.deleteMetric(metric.id)
                            onBack()
                        }
                    },
                )
            }
            fieldToDelete?.let { field ->
                val fallback = if (field.isDerived) {
                    stringResource(R.string.trend_field_default_derived)
                } else {
                    stringResource(R.string.trend_field_name)
                }
                ConfirmDialog(
                    title = stringResource(R.string.trend_field_delete_confirm_title),
                    text = stringResource(R.string.trend_field_delete_confirm_text, field.name.ifBlank { fallback }),
                    confirmLabel = stringResource(R.string.trend_field_delete),
                    destructive = true,
                    onDismissRequest = { fieldToDelete = null },
                    onConfirm = {
                        fields = fields.filterNot { it.id == field.id }
                        fieldToDelete = null
                    },
                )
            }
            if (showTimePicker) {
                TrendTimePickerDialog(
                    initialHour = reminderHour,
                    initialMinute = reminderMinute,
                    onDismiss = { showTimePicker = false },
                    onConfirm = { hour, minute ->
                        reminderHour = hour
                        reminderMinute = minute
                        showTimePicker = false
                    },
                )
            }
        },
        sheets = {
            if (showColorPicker) {
                ColorPickerBottomSheet(
                    onDismissRequest = { showColorPicker = false },
                    initialSelection = colorSpec.toInitialSelection(scheme),
                    onColorSelected = { selection ->
                        colorSpec = selection.toColorSpec(scheme)
                        showColorPicker = false
                    },
                )
            }
        },
    ) {
        column(bottomContentPadding = ContentBottom) {
            section {
                inputRow(
                    label = stringResource(R.string.trend_edit_name),
                    value = name,
                    onValueChange = { name = it },
                    placeholder = stringResource(R.string.trend_edit_name_hint),
                )
                inputRow(
                    label = stringResource(R.string.trend_edit_category),
                    value = category,
                    onValueChange = { category = it },
                    placeholder = stringResource(R.string.trend_edit_category_hint),
                )
            }
            section {
                inputRow(
                    label = stringResource(R.string.trend_edit_unit),
                    value = unit,
                    onValueChange = { unit = it },
                    placeholder = stringResource(R.string.trend_edit_unit_hint),
                    subtitle = stringResource(R.string.trend_edit_unit_note),
                    subtitleMaxLines = 2,
                )
            }
            section(title = stringResource(R.string.trend_edit_decimals)) {
                item { shape ->
                    LunoGroupItem(shape = shape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = PageGutter, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                        ) {
                            (0..TrendMaxDecimals).forEach { digits ->
                                PressFilterChip(
                                    selected = decimals == digits,
                                    onClick = { decimals = digits },
                                    label = { Text(stringResource(R.string.trend_edit_decimals_value, digits)) },
                                )
                            }
                        }
                    }
                }
            }
            section(title = stringResource(R.string.trend_edit_fields)) {
                fields.forEachIndexed { index, field ->
                    row(
                        title = field.name.trim().ifEmpty {
                            if (field.isDerived) {
                                stringResource(R.string.trend_field_default_derived)
                            } else {
                                val measuredIndex = fields.filter { it.isMeasured }
                                    .indexOfFirst { it.id == field.id }
                                stringResource(
                                    R.string.trend_slot_value,
                                    (measuredIndex.takeIf { it >= 0 } ?: index) + 1,
                                )
                            }
                        },
                        subtitle = if (field.isDerived) {
                            stringResource(R.string.trend_field_derived_summary, field.formula.ifBlank { "—" })
                        } else {
                            stringResource(R.string.trend_field_measured_summary)
                        },
                        leading = {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (field.isDerived) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            colorSpec.toColor()
                                        },
                                    ),
                            )
                        },
                        trailing = {
                            PressIconButton(onClick = { removeField(field) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.trend_field_delete),
                                )
                            }
                        },
                        onClick = { editingFieldId = field.id },
                    )
                }
                row(
                    title = stringResource(R.string.trend_field_add_measured),
                    enabled = fields.count { it.isMeasured } < TrendMaxMeasuredFields,
                    onClick = {
                        fields = fields + TrendField(id = nextMeasuredId(), kind = TrendFieldKind.MEASURED)
                    },
                )
                row(
                    title = stringResource(R.string.trend_field_add_derived),
                    enabled = fields.count { it.isDerived } < TrendMaxDerivedFields,
                    onClick = {
                        fields = fields + TrendField(id = nextDerivedId(), kind = TrendFieldKind.DERIVED)
                    },
                )
            }
            section {
                row(
                    title = stringResource(R.string.trend_edit_color),
                    leading = {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colorSpec.toColor()),
                        )
                    },
                    onClick = { showColorPicker = true },
                )
            }
            section(title = stringResource(R.string.trend_edit_reminder)) {
                switchRow(
                    title = stringResource(R.string.trend_edit_reminder_enable),
                    checked = reminderEnabled,
                    onCheckedChange = { reminderEnabled = it },
                )
                if (reminderEnabled) {
                    row(
                        title = stringResource(R.string.trend_edit_reminder_time),
                        subtitle = stringResource(
                            R.string.trend_edit_reminder_time_value,
                            reminderHour,
                            reminderMinute,
                        ),
                        onClick = { showTimePicker = true },
                    )
                    item { shape ->
                        LunoGroupItem(shape = shape) {
                            Text(
                                text = stringResource(R.string.trend_edit_reminder_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = PageGutter, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    editingField?.let { field ->
        val index = fields.indexOfFirst { it.id == field.id }
        TrendFieldEditorDialog(
            field = field,
            measuredFields = fields.filter { it.isMeasured },
            onDismiss = { editingFieldId = null },
            onSave = { next ->
                updateField(next)
                editingFieldId = null
            },
            onMoveUp = if (index > 0) {
                {
                    fields = fields.toMutableList().also { list ->
                        val previous = list[index - 1]
                        list[index - 1] = list[index]
                        list[index] = previous
                    }
                }
            } else {
                null
            },
            onMoveDown = if (index in 0 until fields.lastIndex) {
                {
                    fields = fields.toMutableList().also { list ->
                        val next = list[index + 1]
                        list[index + 1] = list[index]
                        list[index] = next
                    }
                }
            } else {
                null
            },
        )
    }
}

/** 提醒时间选择：M3 表盘装在底部锚定卡片里，与习惯提醒同一套。 */
@Composable
private fun TrendTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val state = rememberLunoTimePickerState(initialHour, initialMinute)
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.trend_edit_reminder_time),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoTimePicker(state = state)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            PressTextButton(onClick = dismiss) {
                Text(stringResource(hunoia.luno.design.R.string.cancel))
            }
            PressTextButton(
                onClick = {
                    onConfirm(state.hour, state.minute)
                    dismiss()
                },
            ) {
                Text(stringResource(hunoia.luno.design.R.string.confirm))
            }
        }
    }
}
