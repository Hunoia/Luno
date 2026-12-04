package hunoia.luno.domain.system

import android.content.Context
import hunoia.luno.R
import hunoia.luno.bridge.ui.ToastPresenter
import hunoia.luno.bridge.ui.showSystemToastCompat
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 动作执行等非页面提示的呈现器（组装根注入，见 [hunoia.luno.bridge.ui.setToastPresenter]）。
 *
 * 类型是 [NotificationKind.PROMPT]，默认预设「提示」的呈现方式是 [NotificationMode.TOAST]
 *（系统 Toast 浮层）；用户也可以把它换成标准 / 实时 / 超级岛。调用方只给文本与图标，
 * 不覆盖呈现方式。Toast 模式**不需要通知权限**，浮层直接弹；权限缺失只影响该类型被
 * 用户改成通知类呈现的场景（那种情况回退系统 Toast）。长提示传 `timeoutSeconds = 5`
 * 兜底（系统 Toast 只有短 / 长两档，门面按秒数映射）。
 */
class ConfigurableToastPresenter : ToastPresenter {
    override fun present(
        text: String,
        iconPath: String?,
        long: Boolean,
    ) {
        // 读配置 / 投递都是异步（DataStore + 岛事务），统一在进程级 scope 里做。
        AppContext.applicationScope?.launch(Dispatchers.IO) {
            val app = runCatching { AppContext.get() }.getOrNull() ?: return@launch
            val result = runCatching {
                LunoNotifier.get(app).post(toastSpec(app, text, iconPath, long))
            }.getOrNull()
            if (result == null || result == NotificationPostResult.SKIPPED) {
                // 非通知类呈现投递失败（预设改成了标准 / 岛但没有权限等）：
                // 回退系统 Toast，动作提示不能静默消失。Toast 模式本身不走这里
                // （系统 Toast 不需要权限，直接弹完）。
                showSystemToastCompat(text, long)
            }
        }
    }

    private fun toastSpec(
        app: Context,
        text: String,
        iconPath: String?,
        long: Boolean,
    ): NotificationSpec = NotificationSpec(
        kind = NotificationKind.PROMPT,
        notificationId = hunoia.luno.config.model.notification.NotificationIds.PROMPT,
        content = NotificationContent(
            title = app.getString(R.string.toast_prompt_title),
            text = text,
            capsuleText = text,
        ),
        ongoing = false,
        // 通知栏条目可划掉，但岛要以 ongoing 语义投递，否则 HyperOS 不建可展开的大岛。
        islandOngoing = true,
        iconPath = iconPath,
        autoCancel = true,
        timeoutSeconds = if (long) LONG_TIMEOUT_SECONDS else null,
        category = NotificationCategory.STATUS,
        showWhen = false,
        silent = true,
    )

    private companion object {
        /** 长提示的兜底超时（秒）；短提示用预设 `toastSeconds`（默认 3）。 */
        const val LONG_TIMEOUT_SECONDS = 5
    }
}
