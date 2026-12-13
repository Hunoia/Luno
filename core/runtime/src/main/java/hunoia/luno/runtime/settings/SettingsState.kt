package hunoia.luno.runtime.settings

import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GlobalGestureSettings
import hunoia.luno.config.model.data.SubGestureSettings
import hunoia.luno.core.domain.ActionLibrarySettings

data class SettingsState(
    val initialSettings: InitialSettings = InitialSettings(),
    val advancedSettings: AdvancedSettings = AdvancedSettings(),
    val gestureSettings: GestureSettings = GestureSettings(),
    val actionSettings: ActionSettings = ActionSettings(),
    val gestureButtons: List<GestureButton> = emptyList(),
    val globalGesture: GlobalGestureSettings = GlobalGestureSettings(),
    val subGestureSettings: SubGestureSettings = SubGestureSettings(),
    val actionLibrarySettings: ActionLibrarySettings = ActionLibrarySettings(),
)
