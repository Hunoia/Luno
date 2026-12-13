package hunoia.luno.gesture.settings.button

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MinGestureButtonLength
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.gesture.R as GestureR

@Composable
fun GestureButtonPhysicalParamsCard(
    gestureButton: GestureButton,
    mirrorHorizontal: Boolean,
    vm: GestureButtonSettingsVM,
    onAngleClick: () -> Unit,
    onVibrationClick: () -> Unit,
    onTriggerDistanceClick: () -> Unit,
) {
    group(title = stringResource(id = GestureR.string.physical_params)) {
        row(
            title = stringResource(id = GestureR.string.gesture_angles),
            icon = LunoIcons.Straighten,
            onClick = onAngleClick,
        )
        row(
            title = stringResource(id = GestureR.string.gesture_button_vibration),
            icon = LunoIcons.Vibration,
            onClick = onVibrationClick,
        )
        row(
            title = stringResource(id = GestureR.string.gesture_button_trigger_distance),
            icon = LunoIcons.Settings,
            onClick = onTriggerDistanceClick,
        )
        // 与 VM 写入共用同一份夹取，避免滑杆上限与落盘上限分叉。
        val maxWidth = maxGestureButtonWidth(gestureButton)
        val maxHeight = maxGestureButtonHeight(gestureButton)
        var localBtnWidth by remember(gestureButton.bounds.width) {
            mutableFloatStateOf(gestureButton.bounds.width.coerceIn(MinGestureButtonLength, maxWidth))
        }
        var localBtnHeight by remember(gestureButton.bounds.height) {
            mutableFloatStateOf(gestureButton.bounds.height.coerceIn(MinGestureButtonLength, maxHeight))
        }
        var localBtnX by remember(gestureButton.bounds.x) { mutableFloatStateOf(gestureButton.bounds.x) }
        var localBtnY by remember(gestureButton.bounds.y) { mutableFloatStateOf(gestureButton.bounds.y) }
        val maxX = (1f - gestureButton.bounds.width).coerceAtLeast(0f)
        val maxY = (1f - gestureButton.bounds.height).coerceAtLeast(0f)
        val displayedX = localBtnX.coerceIn(0f, maxX)
        val displayedY = localBtnY.coerceIn(0f, maxY)
        val displayedWidth = localBtnWidth.coerceIn(MinGestureButtonLength, maxWidth)
        val displayedHeight = localBtnHeight.coerceIn(MinGestureButtonLength, maxHeight)
        sliderRow(
            value = displayedX,
            onValueChange = {
                localBtnX = it
                vm.onGestureButtonXChange(it)
            },
            onValueChangeFinished = { vm.onGestureButtonAdjustFinish() },
            text = stringResource(id = GestureR.string.gesture_button_x),
            valueDisplay = { "${(it * 100).toInt()}%" },
            valueRange = 0f..maxX,
        )
        sliderRow(
            value = displayedY,
            onValueChange = {
                localBtnY = it
                vm.onGestureButtonYChange(it)
            },
            onValueChangeFinished = { vm.onGestureButtonAdjustFinish() },
            text = stringResource(id = GestureR.string.gesture_button_y),
            valueDisplay = { "${(it * 100).toInt()}%" },
            valueRange = 0f..maxY,
        )
        sliderRow(
            value = displayedWidth,
            onValueChange = {
                localBtnWidth = it
                vm.onGestureButtonWidthChange(it)
            },
            onValueChangeFinished = { vm.onGestureButtonAdjustFinish() },
            text = stringResource(id = GestureR.string.gesture_button_width),
            valueDisplay = { "${(it * 100).toInt()}%" },
            valueRange = MinGestureButtonLength..maxWidth,
        )
        sliderRow(
            value = displayedHeight,
            onValueChange = {
                localBtnHeight = it
                vm.onGestureButtonHeightChange(it)
            },
            onValueChangeFinished = { vm.onGestureButtonAdjustFinish() },
            text = stringResource(id = GestureR.string.gesture_button_height),
            valueDisplay = { "${(it * 100).toInt()}%" },
            valueRange = MinGestureButtonLength..maxHeight,
        )
        switchRow(
            title = stringResource(id = GestureR.string.gesture_button_mirror),
            checked = mirrorHorizontal,
            onCheckedChange = { vm.onGestureButtonMirrorHorizontalChange(it) },
        )
    }
}
