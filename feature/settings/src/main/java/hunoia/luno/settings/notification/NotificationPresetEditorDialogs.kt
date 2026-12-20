package hunoia.luno.settings.notification

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import hunoia.luno.actions.library.IconPickerSheet
import hunoia.luno.settings.R
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.toArgb
import hunoia.luno.ui.icon.LunoIcons

/** 通知预设编辑页的全部弹层：图标选择 / 统一取色 / 删除确认。 */
@Composable
internal fun NotificationPresetEditorDialogs(
    state: NotificationPresetEditorState,
    scheme: ColorScheme,
    onPickIcon: (String?, NotificationIconTarget) -> Unit,
    onDeleteConfirm: () -> Unit,
) {
    val iconTarget = state.iconTarget
    if (iconTarget != null) {
        val currentKey = when (iconTarget) {
            NotificationIconTarget.Preset -> state.style.icon

            is NotificationIconTarget.Slot,
            is NotificationIconTarget.PresetAction,
            -> null
        }
        IconPickerSheet(
            onDismissRequest = { state.iconTarget = null },
            onPick = { key ->
                state.iconTarget = null
                onPickIcon(key, iconTarget)
            },
            currentKey = currentKey,
            defaultIcon = LunoIcons.Mark,
        )
    }
    val colorTarget = state.colorTarget
    if (colorTarget != null) {
        ColorPickerBottomSheet(
            onDismissRequest = { state.colorTarget = null },
            initialSelection = ColorSelection.Custom(
                state.colorFor(colorTarget)?.let { Color(it) } ?: scheme.primary,
            ),
            onColorSelected = { selection ->
                val argb = selection.toArgb(scheme)
                state.colorTarget = null
                state.applyColor(colorTarget, argb)
            },
        )
    }
    if (state.showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.notification_preset_delete_confirm_title, state.draft.name),
            text = stringResource(R.string.notification_preset_delete_hint),
            destructive = true,
            onDismissRequest = { state.showDeleteConfirm = false },
            onConfirm = {
                state.showDeleteConfirm = false
                onDeleteConfirm()
            },
        )
    }
}
