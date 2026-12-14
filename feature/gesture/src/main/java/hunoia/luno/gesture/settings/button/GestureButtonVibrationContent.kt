package hunoia.luno.gesture.settings.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.ui.component.LunoColumn
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.NoSpacing
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.gesture.R as GestureR

@Composable
fun GestureButtonVibrationContent(
    button: GestureButton,
    vm: GestureButtonSettingsVM,
) {
    // 横向边距由 LunoSheet 统一提供，这里只排纵向间距。
    LunoColumn(
        contentPadding = NoSpacing,
        topPadding = SheetContentTopPadding,
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        group(title = stringResource(GestureR.string.vibration_group_slide)) {
            switchRow(
                title = stringResource(GestureR.string.vibration_slide),
                checked = button.slideVibrate,
                onCheckedChange = { vm.onSlideVibrateChange(it) },
            )
            switchRow(
                title = stringResource(GestureR.string.vibration_long_slide),
                checked = button.longSlideVibrate,
                onCheckedChange = { vm.onLongSlideVibrateChange(it) },
            )
        }
        group(title = stringResource(GestureR.string.vibration_group_hold)) {
            switchRow(
                title = stringResource(GestureR.string.vibration_slide_hold),
                checked = button.slideHoldVibrate,
                onCheckedChange = { vm.onSlideHoldVibrateChange(it) },
            )
            switchRow(
                title = stringResource(GestureR.string.vibration_long_slide_hold),
                checked = button.longSlideHoldVibrate,
                onCheckedChange = { vm.onLongSlideHoldVibrateChange(it) },
            )
        }
        group(title = stringResource(GestureR.string.vibration_group_tap)) {
            switchRow(
                title = stringResource(GestureR.string.vibration_tap),
                checked = button.tapVibrate,
                onCheckedChange = { vm.onTapVibrateChange(it) },
            )
            switchRow(
                title = stringResource(GestureR.string.vibration_long_press),
                checked = button.longPressVibrate,
                onCheckedChange = { vm.onLongPressVibrateChange(it) },
            )
        }
    }
}
