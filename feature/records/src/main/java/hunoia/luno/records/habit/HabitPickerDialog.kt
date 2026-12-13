package hunoia.luno.records.habit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.Habit
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.theme.BadgeIconSize
import hunoia.luno.ui.theme.SheetListMaxHeight
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.toColor

/**
 * 习惯选择弹窗：给面板「习惯部件」添加时指定目标习惯。
 * 选中即回调，由调用方把 habitId 写进 `Kind.Internal.params`（architecture §9.2）。
 */
@Composable
fun HabitPickerDialog(
    habits: List<Habit>,
    onSelect: (Habit) -> Unit,
    onDismiss: () -> Unit,
) {
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.habit_pick_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (habits.isEmpty()) {
            Text(
                stringResource(R.string.habit_pick_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = SheetListMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                habits.forEach { habit ->
                    LunoSettingsRow(
                        title = habit.name,
                        modifier = Modifier.fillMaxWidth(),
                        leading = {
                            Box(
                                Modifier
                                    .size(BadgeIconSize)
                                    .clip(CircleShape)
                                    .background(habit.colorSpec.toColor()),
                            )
                        },
                        trailing = {},
                        shape = SmallShape,
                        onClick = {
                            onSelect(habit)
                            dismiss()
                        },
                    )
                }
            }
        }
        PressTextButton(
            onClick = dismiss,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(hunoia.luno.design.R.string.cancel))
        }
    }
}
