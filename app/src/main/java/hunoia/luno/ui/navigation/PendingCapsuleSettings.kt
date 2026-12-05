package hunoia.luno.ui.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 待处理的「从胶囊管理菜单打开胶囊设置页」请求（主进程内）。
 *
 * 胶囊是服务侧 overlay（`:service` 进程），只能带 Intent extra 跨进程拉起
 * MainActivity；Activity 写入这里，导航图消费一次即进对应设置页。
 * 用进程内 StateFlow 而不是塞进 SavedState：它是一次性导航意图，不该在进程重建后重放。
 */
object PendingCapsuleSettings {

    /** 目标设置页：通知胶囊 / 结果胶囊。 */
    private val _requested = MutableStateFlow<CapsuleTarget?>(null)
    val requested: StateFlow<CapsuleTarget?> = _requested.asStateFlow()

    fun request(target: CapsuleTarget) {
        _requested.value = target
    }

    fun consume() {
        _requested.value = null
    }
}

/** 胶囊设置页目标（导航图按它选 `FloatBallNotificationCapsule` / `FloatBallResultCapsule`）。 */
enum class CapsuleTarget { NOTIFICATION, RESULT }
