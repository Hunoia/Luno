package hunoia.luno.runtime.floatball

import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.recognition.RecognitionDisplay
import hunoia.luno.config.model.recognition.RecognitionSettings

/**
 * 悬浮球服务是否已无事可做（纯函数，便于单测）。
 *
 * 手势总闸关，或球 / 通知胶囊 / 直执行规则 / 场景胶囊都不需要，且没有临时悬浮窗
 * 在显示或显示在途时，服务可以退出。
 */
internal fun shouldStopFloatBallService(
    gestureEnabled: Boolean,
    settings: FloatBallSettings,
    recognition: RecognitionSettings,
    visibility: ButtonVisibilitySettings,
    overlayPending: Boolean,
): Boolean = (
    !gestureEnabled ||
        (
            !settings.enabled && !settings.notificationCapsule.enabled &&
                !needsHostForRecognition(recognition) && !hasSceneCapsule(visibility)
            )
    ) && !overlayPending

/** 是否有「必须由本服务执行」的规则：直执行档且至少有一个来源在读。 */
internal fun needsHostForRecognition(settings: RecognitionSettings): Boolean {
    val readsAnySource = settings.notificationReadEnabled ||
        settings.clipboardReadEnabled ||
        settings.sceneEnabled
    return readsAnySource && settings.rules.any {
        it.enabled && it.isValid && it.effectiveDisplay == RecognitionDisplay.Direct
    }
}

/** 是否有启用中的场景配了结果胶囊输出。 */
internal fun hasSceneCapsule(visibility: ButtonVisibilitySettings): Boolean = visibility.profiles.any { it.enabled && (it.enterCapsule != null || it.exitCapsule != null) }
