package hunoia.luno.runtime.settings

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.core.LunoLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class SettingsStore(
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private var started = false
    private var job: Job? = null

    fun start() {
        if (started) return
        started = true
        job = scope.launch(Dispatchers.Main.immediate) {
            val runtimeSettings = combine(
                ConfigProvider.gestureButtons,
                ConfigProvider.advancedSettings,
                ConfigProvider.gestureSettings,
                ConfigProvider.actionSettings,
            ) { gestureButtons, advancedSettings, gestureSettings, actionSettings ->
                RuntimeSettingsCore(
                    gestureButtons = gestureButtons,
                    advancedSettings = advancedSettings,
                    gestureSettings = gestureSettings,
                    actionSettings = actionSettings,
                )
            }

            combine(
                runtimeSettings,
                ConfigProvider.initialSettings,
                ConfigProvider.subGestureSettings,
                ConfigProvider.actionLibrarySettings,
                ConfigProvider.globalGesture,
            ) { runtime, initialSettings, subGestureSettings, actionLibrarySettings, globalGesture ->
                SettingsState(
                    gestureButtons = runtime.gestureButtons,
                    advancedSettings = runtime.advancedSettings,
                    gestureSettings = runtime.gestureSettings,
                    actionSettings = runtime.actionSettings,
                    initialSettings = initialSettings,
                    subGestureSettings = subGestureSettings,
                    actionLibrarySettings = actionLibrarySettings,
                    globalGesture = globalGesture,
                )
            }.collectLatest { newState ->
                val old = _state.value
                if (old.initialSettings.gestureEnabled != newState.initialSettings.gestureEnabled) {
                    // 正常用户操作（主页「触钮」总开关），不是异常：INFO 级。
                    // 用 WARN 会让每次开关都进 release 的落盘日志，把真正的告警淹掉。
                    LunoLog.i(
                        "SettingsStore",
                        "gestureEnabled ${old.initialSettings.gestureEnabled}→${newState.initialSettings.gestureEnabled}",
                    )
                }
                _state.value = newState
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        started = false
    }

    fun snapshot(): SettingsState = _state.value
}

private data class RuntimeSettingsCore(
    val gestureButtons: List<GestureButton>,
    val advancedSettings: AdvancedSettings,
    val gestureSettings: GestureSettings,
    val actionSettings: ActionSettings,
)
