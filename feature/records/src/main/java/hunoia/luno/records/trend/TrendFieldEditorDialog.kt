package hunoia.luno.records.trend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import hunoia.luno.config.model.records.TrendField
import hunoia.luno.config.model.records.TrendFormulaIssue
import hunoia.luno.config.model.records.TrendGoalDirection
import hunoia.luno.config.model.records.checkTrendFormula
import hunoia.luno.records.R
import hunoia.luno.ui.component.LunoSwitch
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.theme.ListSpacing

/**
 * 单个字段的编辑弹窗：名称、目标/方向、显示开关；派生字段再加公式与字段选择器。
 *
 * 公式只引用测量字段；保存前校验语法和字段 id。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrendFieldEditorDialog(
    field: TrendField,
    measuredFields: List<TrendField>,
    onDismiss: () -> Unit,
    onSave: (TrendField) -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    var name by remember(field.id) { mutableStateOf(field.name) }
    var formula by remember(field.id) { mutableStateOf(field.formula) }
    var targetText by remember(field.id) {
        mutableStateOf(field.target?.let { formatTrendValue(it, 4) }.orEmpty())
    }
    var direction by remember(field.id) { mutableStateOf(field.goalDirection) }
    var visible by remember(field.id) { mutableStateOf(field.visible) }
    val measuredIds = remember(measuredFields) { measuredFields.map { it.id } }
    val formulaIssue = if (field.isDerived && formula.isNotBlank()) {
        checkTrendFormula(formula.trim(), measuredIds)
    } else if (field.isDerived) {
        TrendFormulaIssue.SYNTAX
    } else {
        null
    }
    val target = targetText.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val targetInvalid = targetText.isNotBlank() && (target == null || !target.isFinite())

    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            Text(
                text = stringResource(
                    if (field.isDerived) R.string.trend_field_edit_derived else R.string.trend_field_edit_measured,
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LunoDialogField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.trend_field_name),
                placeholder = stringResource(R.string.trend_field_name_hint),
            )
            if (field.isDerived) {
                LunoCardInput(
                    value = formula,
                    onValueChange = { formula = it },
                    label = stringResource(R.string.trend_field_formula),
                    placeholder = "{f1}-{f2}",
                    supportingText = when (formulaIssue) {
                        null -> stringResource(R.string.trend_field_formula_note)
                        TrendFormulaIssue.SYNTAX -> stringResource(R.string.trend_edit_formula_syntax)
                        TrendFormulaIssue.UNKNOWN_FIELD -> stringResource(R.string.trend_edit_formula_placeholder)
                    },
                    isError = formulaIssue != null,
                    singleLine = false,
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                    verticalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    measuredFields.forEachIndexed { index, measured ->
                        PressFilterChip(
                            selected = false,
                            onClick = { formula = formula + "{${measured.id}}" },
                            label = {
                                Text(
                                    measured.name.trim().ifEmpty {
                                        stringResource(R.string.trend_slot_value, index + 1)
                                    },
                                )
                            },
                        )
                    }
                }
            }
            LunoDialogField(
                value = targetText,
                onValueChange = { targetText = it },
                label = stringResource(R.string.trend_field_target),
                placeholder = stringResource(R.string.trend_edit_target_hint),
                isError = targetInvalid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                verticalArrangement = Arrangement.spacedBy(ListSpacing),
            ) {
                TrendGoalDirection.entries.forEach { item ->
                    PressFilterChip(
                        selected = direction == item,
                        onClick = { direction = item },
                        label = { Text(trendGoalLabel(item)) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.trend_field_visible),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                LunoSwitch(checked = visible, onCheckedChange = { visible = it })
            }
        }
        if (onMoveUp != null || onMoveDown != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                onMoveUp?.let { move ->
                    PressTextButton(onClick = move) {
                        Text(stringResource(R.string.trend_field_move_up))
                    }
                }
                onMoveDown?.let { move ->
                    PressTextButton(onClick = move) {
                        Text(stringResource(R.string.trend_field_move_down))
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressTextButton(onClick = dismiss) {
                Text(stringResource(hunoia.luno.design.R.string.cancel))
            }
            SheetActionButtons(
                onDismiss = dismiss,
                onConfirm = {
                    if (formulaIssue == null && !targetInvalid) {
                        onSave(
                            field.copy(
                                name = name.trim(),
                                formula = if (field.isDerived) formula.trim() else "",
                                target = target,
                                goalDirection = direction,
                                visible = visible,
                            ),
                        )
                        dismiss()
                    }
                },
                confirmLabel = stringResource(R.string.trend_save),
                confirmEnabled = formulaIssue == null && !targetInvalid,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
