package hunoia.luno.records.record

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
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryFormulaIssue
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.checkEntryFormula
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.row.LunoDropdownRow
import hunoia.luno.ui.component.row.LunoSwitchRow
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.SmallShape

/**
 * 单个字段的编辑弹窗：名称、目标/方向、显示开关；派生字段再加公式与字段选择器。
 *
 * 公式只引用测量字段；保存前校验语法和字段 id。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryFieldEditorDialog(
    field: EntryField,
    measuredFields: List<EntryField>,
    onDismiss: () -> Unit,
    onSave: (EntryField) -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    var name by remember(field.id) { mutableStateOf(field.name) }
    var formula by remember(field.id) { mutableStateOf(field.formula) }
    var targetText by remember(field.id) {
        mutableStateOf(field.target?.let { "%.1f".format(java.util.Locale.getDefault(), it) }.orEmpty())
    }
    var direction by remember(field.id) { mutableStateOf(field.goalDirection) }
    var visible by remember(field.id) { mutableStateOf(field.visible) }
    val measuredIds = remember(measuredFields) { measuredFields.map { it.id } }
    val formulaIssue = if (field.isDerived && formula.isNotBlank()) {
        checkEntryFormula(formula.trim(), measuredIds)
    } else if (field.isDerived) {
        EntryFormulaIssue.SYNTAX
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (field.isDerived) R.string.trend_field_edit_derived else R.string.trend_field_edit_measured,
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                onMoveUp?.let { move ->
                    LunoIconButton(
                        icon = LunoIcons.ArrowUpward,
                        contentDescription = stringResource(R.string.trend_field_move_up),
                        onClick = move,
                    )
                }
                onMoveDown?.let { move ->
                    LunoIconButton(
                        icon = LunoIcons.ArrowDownward,
                        contentDescription = stringResource(R.string.trend_field_move_down),
                        onClick = move,
                    )
                }
            }
            LunoDialogField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.trend_field_name),
                placeholder = stringResource(R.string.trend_field_name_hint),
            )
            if (field.isDerived) {
                LunoDialogField(
                    value = formula,
                    onValueChange = { formula = it },
                    label = stringResource(R.string.trend_field_formula),
                    placeholder = "{f1}-{f2}",
                    isError = formulaIssue != null,
                    singleLine = false,
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                Text(
                    text = when (formulaIssue) {
                        null -> stringResource(R.string.trend_field_formula_note)
                        EntryFormulaIssue.SYNTAX -> stringResource(R.string.trend_edit_formula_syntax)
                        EntryFormulaIssue.UNKNOWN_FIELD -> stringResource(R.string.trend_edit_formula_placeholder)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (formulaIssue != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                    verticalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    measuredFields.forEachIndexed { index, measured ->
                        PressTextButton(onClick = { formula = formula + "{${measured.id}}" }) {
                            Text(
                                measured.name.trim().ifEmpty {
                                    stringResource(R.string.trend_slot_value, index + 1)
                                },
                            )
                        }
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
            val directionOptions = EntryGoalDirection.entries.map { stringResource(directionLabelRes(it)) }
            LunoDropdownRow(
                title = stringResource(R.string.trend_field_goal),
                options = directionOptions,
                selectedIndex = EntryGoalDirection.entries.indexOf(direction),
                onSelect = { direction = EntryGoalDirection.entries[it] },
                shape = SmallShape,
            )
            LunoSwitchRow(
                title = stringResource(R.string.trend_field_visible),
                checked = visible,
                onCheckedChange = { visible = it },
                modifier = Modifier.fillMaxWidth(),
                shape = SmallShape,
            )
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
        )
    }
}
