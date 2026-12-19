package hunoia.luno.domain.system

import android.content.ComponentName
import android.content.Context
import hunoia.luno.bridge.system.AccessibilitySettings
import hunoia.luno.bridge.system.hasWriteSecureSettingsPermission
import hunoia.luno.service.SideGestureService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 启停本应用的无障碍服务（运行状态明细里的无障碍开关用）。
 *
 * - 开：复用 [EnableAccessibilityUseCase] 的写入链路（token 就位再开总闸，保留其它组件）。
 * - 关：原子地从 `ENABLED_ACCESSIBILITY_SERVICES` 摘掉本应用的 token，保留其它无障碍组件。
 *
 * 两种方向都需 `WRITE_SECURE_SETTINGS`（一般经 Shizuku 授予）；没有权限时返回 false，
 * 由调用方降级跳系统无障碍设置。
 */
object SetAccessibilityEnabledUseCase {
    suspend fun setEnabled(
        context: Context,
        enabled: Boolean,
    ): Boolean {
        if (enabled) return EnableAccessibilityUseCase.enable(context, forceRebind = true)
        return withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            if (!appContext.hasWriteSecureSettingsPermission()) return@withContext false
            AccessibilitySettings.setEnabled(
                appContext,
                ComponentName(appContext, SideGestureService::class.java),
                false,
            )
        }
    }
}
