package hunoia.luno.gesture.settings.button

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.util.fastForEach
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaron.compose.component.UDFComponent
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.gesture.bounds
import hunoia.luno.gesture.mirroredButton
import hunoia.luno.gesture.settings.GestureActionTarget
import hunoia.luno.gesture.settings.button.GestureButtonSettingsUiEvent
import hunoia.luno.gesture.settings.button.GestureButtonSettingsUiState
import hunoia.luno.gesture.settings.subgesture.GestureButtonAngleContent
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.DisabledAlpha
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.toMarkColor
import hunoia.luno.gesture.R as GestureR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureButtonSettingsScreen(
    onBack: () -> Unit,
    onNavToActionSelect: (GestureActionTarget) -> Unit = {},
    onNavToButtonAlert: (String) -> Unit = {},
    vm: GestureButtonSettingsVM = viewModel(),
) {
    var showVibrationSettings by remember { mutableStateOf(false) }
    var showTriggerDistanceSettings by remember { mutableStateOf(false) }
    var showGestureAngles by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    UDFComponent<GestureButtonSettingsUiState, GestureButtonSettingsUiEvent>(component = vm.udfComponent, onEvent = { }) { uiState ->
        if (uiState.showDeleteWarningDialog) {
            ConfirmDialog(
                onDismissRequest = { vm.showDeleteWarningDialog(false) },
                title = stringResource(id = GestureR.string.delete_gesture_button_warning),
                text = stringResource(id = GestureR.string.delete_gesture_button_warning_desc),
                destructive = true,
                onConfirm = { vm.deleteGestureButton() },
            )
        }
        LunoPage(
            title = uiState.gestureButton?.name?.ifEmpty { stringResource(id = hunoia.luno.core.data.R.string.gesture_button) }
                ?: stringResource(id = hunoia.luno.core.data.R.string.gesture_button),
            onBack = onBack,
            postfixTitle = {
                if (uiState.gestureButton != null) {
                    Box(
                        modifier = Modifier
                            .padding(start = CardInnerSpacing)
                            .size(MarkColorSize)
                            .background(
                                color = uiState.gestureButton.colorSpec.toMarkColor(),
                                shape = CircleShape,
                            ),
                    )
                }
            },
            actions = {
                if (uiState.gestureButton != null && !uiState.gestureButton.isDefault) {
                    LunoIconButton(
                        icon = LunoIcons.Delete,
                        contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                        onClick = { vm.showDeleteWarningDialog(true) },
                    )
                }
            },
            floatingContent = {
                GestureButtonBoundsOverlay(uiState)
            },
            dialogs = {
                val sheetButton = uiState.gestureButton
                if (showGestureAngles && sheetButton != null) {
                    GestureButtonAngleContent(
                        angle = sheetButton.angle,
                        onDismissRequest = { showGestureAngles = false },
                        onConfirm = {
                            vm.updateGestureButtonAngle(it)
                            showGestureAngles = false
                        },
                    )
                }
            },
            sheets = {
                val sheetButton = uiState.gestureButton
                if (showVibrationSettings && sheetButton != null) {
                    LunoSheet(
                        onDismissRequest = { showVibrationSettings = false },
                        title = stringResource(GestureR.string.gesture_button_vibration),
                    ) {
                        GestureButtonVibrationContent(button = sheetButton, vm = vm)
                    }
                }
                if (showTriggerDistanceSettings && sheetButton != null) {
                    LunoSheet(
                        onDismissRequest = { showTriggerDistanceSettings = false },
                        title = stringResource(GestureR.string.gesture_button_trigger_distance),
                    ) {
                        GestureButtonTriggerDistanceContent(button = sheetButton, vm = vm)
                    }
                }
            },
        ) {
            list(state = listState) {
                lazy {
                    val gestureButton = uiState.gestureButton
                    if (gestureButton != null) {
                        fun setExpandedGroup(group: GestureActionGroup, expanded: Boolean) {
                            vm.setExpandedActionGroup(if (expanded) group else null)
                        }
                        item {
                            group(title = stringResource(GestureR.string.gesture_effect_group)) {
                                // 单行用 LargeShape（可配置的列表圆角），走 item 逃生口保留原形状。
                                item { _ ->
                                    LunoSettingsRow(
                                        title = stringResource(GestureR.string.gesture_button_alert_row),
                                        subtitle = stringResource(GestureR.string.gesture_button_alert_row_hint),
                                        icon = LunoIcons.PlayArrow,
                                        shape = LargeShape,
                                        onClick = { onNavToButtonAlert(gestureButton.id) },
                                    )
                                }
                            }
                        }
                        item {
                            group(
                                title = stringResource(id = GestureR.string.trigger_actions),
                            ) {
                                // 动作卡自带序号/圆角，依赖外层组画分割线；走 item 逃生口。
                                item { _ ->
                                    GestureButtonTapActionsCard(
                                        gestureButton = gestureButton,
                                        onNavToActionSelect = onNavToActionSelect,
                                        expanded = uiState.expandedActionGroup == GestureActionGroup.Tap,
                                        onExpandedChange = { setExpandedGroup(GestureActionGroup.Tap, it) },
                                    )
                                }
                                item { _ ->
                                    GestureButtonSlideActionsCard(
                                        gestureButton = gestureButton,
                                        onNavToActionSelect = onNavToActionSelect,
                                        expanded = uiState.expandedActionGroup == GestureActionGroup.Slide,
                                        onExpandedChange = { setExpandedGroup(GestureActionGroup.Slide, it) },
                                    )
                                }
                                item { _ ->
                                    GestureButtonSlideHoldActionsCard(
                                        gestureButton = gestureButton,
                                        onNavToActionSelect = onNavToActionSelect,
                                        expanded = uiState.expandedActionGroup == GestureActionGroup.SlideHold,
                                        onExpandedChange = { setExpandedGroup(GestureActionGroup.SlideHold, it) },
                                    )
                                }
                                item { _ ->
                                    GestureButtonLongSlideActionsCard(
                                        gestureButton = gestureButton,
                                        onNavToActionSelect = onNavToActionSelect,
                                        expanded = uiState.expandedActionGroup == GestureActionGroup.LongSlide,
                                        onExpandedChange = { setExpandedGroup(GestureActionGroup.LongSlide, it) },
                                    )
                                }
                                item { _ ->
                                    GestureButtonLongSlideHoldActionsCard(
                                        gestureButton = gestureButton,
                                        onNavToActionSelect = onNavToActionSelect,
                                        expanded = uiState.expandedActionGroup == GestureActionGroup.LongSlideHold,
                                        onExpandedChange = { setExpandedGroup(GestureActionGroup.LongSlideHold, it) },
                                    )
                                }
                            }
                        }
                        item {
                            GestureButtonPhysicalParamsCard(
                                gestureButton = gestureButton,
                                mirrorHorizontal = uiState.mirrorHorizontal,
                                vm = vm,
                                onAngleClick = { showGestureAngles = true },
                                onVibrationClick = { showVibrationSettings = true },
                                onTriggerDistanceClick = { showTriggerDistanceSettings = true },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 触钮位置浮层：把当前所有触钮（含镜像）的热区按屏幕比例画在编辑页上，
 * 调 X/Y/宽/高时随滑动实时更新，正在调的那一个用满色高亮。
 *
 * 挂在模板的 `floatingContent`（Scaffold 之后的兄弟节点）上：既画在内容之上，
 * `drawBehind` 不消费触摸事件，滑杆照常可拖。
 */
@Composable
private fun GestureButtonBoundsOverlay(uiState: GestureButtonSettingsUiState) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                uiState.gestureButtons.fastForEach { button ->
                    fun drawTarget(targetButton: GestureButton) {
                        val bounds = targetButton.bounds()
                        val color = targetButton.colorSpec.toMarkColor(scheme)
                        val highlight = uiState.isGestureButtonAdjusting &&
                            button.id == uiState.gestureButton?.id
                        drawRect(
                            color = when (highlight) {
                                true -> color
                                else -> color.copy(alpha = DisabledAlpha)
                            },
                            topLeft = bounds.topLeft,
                            size = bounds.size,
                        )
                    }
                    drawTarget(button)
                    if (button.mirrorHorizontal) {
                        button.mirroredButton()?.let { drawTarget(it) }
                    }
                }
            },
    )
}
