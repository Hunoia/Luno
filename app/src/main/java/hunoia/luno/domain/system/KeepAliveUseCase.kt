package hunoia.luno.domain.system

import android.content.Context
import android.content.Intent
import hunoia.luno.R
import hunoia.luno.bridge.system.hasWriteSecureSettingsPermission
import hunoia.luno.config.ConfigProvider
import hunoia.luno.service.DaemonService

object KeepAliveUseCase {
    suspend fun setEnabled(
        context: Context,
        enabled: Boolean,
        onPermissionRequired: (Int) -> Unit,
    ): Boolean {
        val appContext = context.applicationContext
        if (enabled && !appContext.hasWriteSecureSettingsPermission()) {
            onPermissionRequired(R.string.keep_alive_need_permission)
            return false
        }

        ConfigProvider.updateAdvancedSettings { it.copy(keepAliveEnabled = enabled) }

        val intent = Intent(appContext, DaemonService::class.java)
        if (enabled) {
            // 显式动作 = 用户刚打开开关（磁盘写发生在 start 之前）：立即拉起不依赖服务再读盘。
            appContext.startForegroundService(intent.setAction(DaemonService.ACTION_USER_ENABLE))
        } else {
            appContext.stopService(intent)
        }
        return true
    }
}
