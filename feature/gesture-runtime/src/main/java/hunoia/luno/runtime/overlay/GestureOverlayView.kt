package hunoia.luno.runtime.overlay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.core.runtime.Events.SubscribeEvent
import hunoia.luno.core.runtime.WallpaperChangedEvent
import hunoia.luno.runtime.gesturepanel.GestureSessionPipeline
import hunoia.luno.runtime.gesturepanel.SideGestureContainer
import hunoia.luno.runtime.settings.SettingsState
import hunoia.luno.ui.navigation.actions.LocalActionLibraryEntries
import hunoia.luno.ui.navigation.actions.LocalActionPanels
import hunoia.luno.ui.navigation.actions.LocalSubGestures
import hunoia.luno.ui.theme.SideGestureTheme
import kotlinx.coroutines.flow.StateFlow

/**
 * 主 overlay 的内容：只负责画。
 *
 * 手势会话状态机在 [GestureSessionPipeline]，输入源在 `touchsource` 包——两者都不由
 * 这个组合决定，所以输入链路调整时窗口不必重建。
 */
@Composable
fun GestureOverlayView(
    pipeline: GestureSessionPipeline,
    settingsState: StateFlow<SettingsState>,
    onSwipeIndicatorVisibilityChanged: (Boolean) -> Unit = {},
) {
    var lastWallpaperChangeMs by remember { mutableLongStateOf(0L) }
    SubscribeEvent(eventClass = WallpaperChangedEvent::class) {
        val now = System.currentTimeMillis()
        if (now - lastWallpaperChangeMs < 500L) return@SubscribeEvent
        lastWallpaperChangeMs = now
    }
    val themeKey = lastWallpaperChangeMs.toString()
    val state by settingsState.collectAsStateWithLifecycle()

    SideGestureTheme(wallpaperChangeTrigger = themeKey) {
        CompositionLocalProvider(
            LocalActionLibraryEntries provides state.actionLibrarySettings.entries,
            LocalActionPanels provides state.actionSettings.actionPanels.panels,
            LocalSubGestures provides state.subGestureSettings.subGestures,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SideGestureContainer(
                    pipeline = pipeline,
                    modifier = Modifier.matchParentSize(),
                    swipeIndicator = state.gestureSettings.swipeIndicator,
                    alertLibrary = state.actionSettings.floatBall.notificationCapsule.alertLibrary,
                    onSwipeIndicatorVisibilityChanged = onSwipeIndicatorVisibilityChanged,
                )
            }
        }
    }
}
