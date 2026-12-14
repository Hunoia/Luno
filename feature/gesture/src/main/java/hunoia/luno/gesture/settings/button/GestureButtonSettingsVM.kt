package hunoia.luno.gesture.settings.button

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.aaron.compose.base.BaseComposeVM
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MaxGestureButtonArea
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MaxLongSlideTriggerDistance
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MaxSlideTriggerDistance
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MinGestureButtonLength
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MinGestureSlideDistanceGap
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MinLongSlideTriggerDistance
import hunoia.luno.config.defaults.data.SettingsUiDefaults.MinSlideTriggerDistance
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GestureButtonAngle
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.gesture.settings.GestureButtonSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class GestureButtonSettingsUiState(
    val gestureButtonSettings: GestureButtonSettings,
    val gestureButtons: List<GestureButton> = emptyList(),
    val mirrorHorizontal: Boolean = true,
    val showDeleteWarningDialog: Boolean = false,
    val isGestureButtonAdjusting: Boolean = false,
    /** 触发动作列表展开态：放 VM，动作选择页返回重组合不丢。 */
    val expandedActionGroup: GestureActionGroup? = null,
) {
    val gestureButton: GestureButton? = gestureButtons.find { it.id == gestureButtonSettings.buttonId }
}

sealed interface GestureButtonSettingsUiEvent

class GestureButtonSettingsVM(savedStateHandle: SavedStateHandle) : BaseComposeVM<GestureButtonSettingsUiState, GestureButtonSettingsUiEvent>() {

    private val gestureButtonSettings = savedStateHandle.toRoute<GestureButtonSettings>()

    override val initialState: GestureButtonSettingsUiState = GestureButtonSettingsUiState(gestureButtonSettings)

    private var loadDataJob: Job? = null

    init {
        loadData()
    }

    fun showDeleteWarningDialog(show: Boolean) {
        updateUiState {
            it.copy(showDeleteWarningDialog = show)
        }
    }

    fun setExpandedActionGroup(group: GestureActionGroup?) {
        updateUiState {
            it.copy(expandedActionGroup = group)
        }
    }

    fun deleteGestureButton() {
        viewModelScope.launch {
            loadDataJob?.cancel()
            GestureConfig.updateButtons {
                it.toMutableList().apply {
                    removeAll { item ->
                        item.id == uiState.gestureButton?.id
                    }
                }
            }
            hunoia.luno.runtime.maintenance.PanelMaintenance.cleanupOrphanResources?.invoke()
        }.invokeOnCompletion {
            finish()
        }
    }

    /** 拖动调整的 live 更新：同 [updateButtonLive]，另置 adjusting 标志（落盘等 onGestureButtonAdjustFinish）。 */
    private fun updateBoundsLive(fieldUpdate: GestureButton.() -> GestureButton) {
        updateUiState {
            val l = it.gestureButtons.toMutableList().also { list ->
                list.forEachIndexed { index, b ->
                    if (b.id == gestureButtonSettings.buttonId) {
                        list[index] = b.fieldUpdate()
                    }
                }
            }
            it.copy(
                gestureButtons = l,
                isGestureButtonAdjusting = true,
            )
        }
    }

    fun onGestureButtonWidthChange(width: Float) = updateBoundsLive {
        copy(bounds = bounds.copy(width = width.coerceIn(MinGestureButtonLength, maxGestureButtonWidth(this))))
    }

    fun onGestureButtonHeightChange(height: Float) = updateBoundsLive {
        copy(bounds = bounds.copy(height = height.coerceIn(MinGestureButtonLength, maxGestureButtonHeight(this))))
    }

    fun onGestureButtonXChange(x: Float) = updateBoundsLive {
        copy(bounds = bounds.copy(x = x.coerceIn(0f, (1f - bounds.width).coerceAtLeast(0f))))
    }

    fun onGestureButtonYChange(y: Float) = updateBoundsLive {
        copy(bounds = bounds.copy(y = y.coerceIn(0f, (1f - bounds.height).coerceAtLeast(0f))))
    }

    fun onGestureButtonAdjustFinish() {
        updateUiState {
            it.copy(isGestureButtonAdjusting = false)
        }
        saveSettings()
    }

    fun updateGestureButtonAngle(angle: GestureButtonAngle) = updateButton {
        if (angle.count != this.angle.count) {
            // 方向数变了：槽位含义整体改变，整组方向动作清空（避免错位继承）。
            copy(
                angle = angle,
                slideActions = hunoia.luno.config.model.DirectionActions(),
                slideHoldActions = hunoia.luno.config.model.DirectionActions(),
                longSlideActions = hunoia.luno.config.model.DirectionActions(),
                longSlideHoldActions = hunoia.luno.config.model.DirectionActions(),
            )
        } else {
            copy(angle = angle)
        }
    }

    private fun updateButtonLive(fieldUpdate: GestureButton.() -> GestureButton) {
        updateUiState {
            val l = it.gestureButtons.toMutableList().also { list ->
                list.forEachIndexed { index, b ->
                    if (b.id == gestureButtonSettings.buttonId) {
                        list[index] = b.fieldUpdate()
                    }
                }
            }
            it.copy(gestureButtons = l)
        }
    }

    private fun updateButton(fieldUpdate: GestureButton.() -> GestureButton) {
        updateButtonLive(fieldUpdate)
        saveSettings()
    }

    fun onSlideVibrateChange(value: Boolean) = updateButton { copy(slideVibrate = value) }
    fun onLongSlideVibrateChange(value: Boolean) = updateButton { copy(longSlideVibrate = value) }
    fun onTapVibrateChange(value: Boolean) = updateButton { copy(tapVibrate = value) }
    fun onLongPressVibrateChange(value: Boolean) = updateButton { copy(longPressVibrate = value) }
    fun onSlideHoldVibrateChange(value: Boolean) = updateButton { copy(slideHoldVibrate = value) }
    fun onLongSlideHoldVibrateChange(value: Boolean) = updateButton { copy(longSlideHoldVibrate = value) }
    fun onSlideTriggerDistanceChange(value: Float) = updateButtonLive {
        val maxSlide = (longSlideTriggerDistance - MinGestureSlideDistanceGap)
            .coerceIn(MinSlideTriggerDistance, MaxSlideTriggerDistance)
        val slide = value.toInt().coerceIn(MinSlideTriggerDistance, maxSlide)
        copy(slideTriggerDistance = slide)
    }
    fun onLongSlideTriggerDistanceChange(value: Float) = updateButtonLive {
        val minLongSlide = (slideTriggerDistance + MinGestureSlideDistanceGap)
            .coerceIn(MinLongSlideTriggerDistance, MaxLongSlideTriggerDistance)
        val longSlide = value.toInt().coerceIn(minLongSlide, MaxLongSlideTriggerDistance)
        copy(longSlideTriggerDistance = longSlide)
    }
    fun onLongPressTriggerDelayMsChange(value: Float) = updateButtonLive { copy(longPressTriggerDelayMs = value.toLong()) }
    fun onDoubleTapTriggerDelayMsChange(value: Float) = updateButtonLive { copy(doubleTapTriggerDelayMs = value.toLong()) }
    fun onSlideHoldTriggerDelayMsChange(value: Float) = updateButtonLive { copy(slideHoldTriggerDelayMs = value.toLong()) }
    fun onLongSlideHoldTriggerDelayMsChange(value: Float) = updateButtonLive { copy(longSlideHoldTriggerDelayMs = value.toLong()) }

    fun onGestureButtonMirrorHorizontalChange(value: Boolean) = updateButton { copy(mirrorHorizontal = value) }

    fun onHoldFireOnReleaseChange(value: Boolean) = updateButton { copy(holdFireOnRelease = value) }

    fun onHoldCancelOnRetreatChange(value: Boolean) = updateButton { copy(holdCancelOnRetreat = value) }

    fun saveSettings() {
        viewModelScope.launch {
            // 按 id 定向合并：整表覆盖会把 :service 侧的运行态改动连同 UI 快照一起写回旧值。
            GestureConfig.updateButtons { current ->
                val edited = uiState.gestureButtons.associateBy { it.id }
                current.map { existing -> edited[existing.id] ?: existing }
            }
        }
    }

    private fun loadData() {
        val gestureButtonSettings = gestureButtonSettings
        loadDataJob = viewModelScope.launch {
            launch {
                GestureConfig
                    .buttons
                    .collectLatest { items ->
                        val button = items.find { it.id == gestureButtonSettings.buttonId }
                        updateUiState {
                            it.copy(
                                gestureButtons = items,
                                mirrorHorizontal = button?.mirrorHorizontal ?: true,
                            )
                        }
                    }
            }
        }
    }
}

/** 触钮宽度上限：不出屏 + 面积上限；UI 滑杆与 VM 写入共用同一份。 */
internal fun maxGestureButtonWidth(button: GestureButton): Float {
    val byBounds = (1f - button.bounds.x).coerceAtLeast(MinGestureButtonLength)
    val byArea = MaxGestureButtonArea / button.bounds.height.coerceAtLeast(MinGestureButtonLength)
    return minOf(byBounds, byArea).coerceAtLeast(MinGestureButtonLength)
}

/** 触钮高度上限：同 [maxGestureButtonWidth]。 */
internal fun maxGestureButtonHeight(button: GestureButton): Float {
    val byBounds = (1f - button.bounds.y).coerceAtLeast(MinGestureButtonLength)
    val byArea = MaxGestureButtonArea / button.bounds.width.coerceAtLeast(MinGestureButtonLength)
    return minOf(byBounds, byArea).coerceAtLeast(MinGestureButtonLength)
}
