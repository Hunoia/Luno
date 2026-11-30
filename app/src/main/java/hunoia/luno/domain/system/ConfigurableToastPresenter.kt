package hunoia.luno.domain.system

import android.content.Context
import hunoia.luno.R
import hunoia.luno.bridge.ui.ToastPresenter
import hunoia.luno.bridge.ui.showSystemToastCompat
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationChannelStyle
import hunoia.luno.config.model.NotificationDisplaySettings
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.NotificationStyle
import hunoia.luno.config.model.TOAST_CHANNEL_ID
import hunoia.luno.config.model.TOAST_NOTIFICATION_ID
import hunoia.luno.config.model.ToastPresentation
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 系统 Toast 提示的可配置呈现器（组装根注入，见 [hunoia.luno.bridge.ui.setToastPresenter]）。
 *
 * 按全局 [ToastPresentation] 分派：TOAST 回退系统 Toast；STANDARD / LIVE / ISLAND / CAPSULE
 * 用通知方式呈现，几秒自动收起。呈现机制（通道、岛 spec、回退链、小图标）走
 * [LunoNotifier] 的同一套门面 —— 这里只给「瞬时提示」的样式，不重复实现投递。
 *
 * Toast 不是 [hunoia.luno.config.model.NotificationKind]：显式传 [NotificationSpec.style]，
 * 因此不参与按类型覆盖，也不会被通道行为设置影响（通道固定 HIGH / 无声 / 无震动）。
 */
class ConfigurableToastPresenter : ToastPresenter {
    override fun present(
        text: String,
        mode: ToastPresentation?,
        iconPath: String?,
    ) {
        // 读配置是异步（DataStore），统一在进程级 scope 里做；present 总是消费——
        // TOAST 分支回退系统 Toast，其余用通知呈现。[mode] 非空 = 强制该方式（每规则覆盖）。
        AppContext.applicationScope?.launch(Dispatchers.IO) {
            // 一次读齐：呈现方式与岛 / 胶囊样式同源，避免两次快照不一致。
            val display = runCatching {
                ConfigProvider.getAdvancedSettings().notificationDisplay
            }.getOrNull()
            val effective = mode ?: display?.toastPresentation ?: ToastPresentation.TOAST
            if (effective == ToastPresentation.TOAST) {
                showSystemToastCompat(text)
                return@launch
            }
            val app = runCatching { AppContext.get() }.getOrNull() ?: return@launch
            // 岛 / 胶囊细节读 Toast 引用的预设（独立于全局预设）。
            val toastStyleConfig = display?.toastStyle() ?: NotificationStyle()
            // Toast 胶囊长度独立于长期通知（默认 20 字），显示不了整句会只剩半句话。
            val capsuleChars = display?.toastCapsuleMaxChars
                ?: NotificationDisplaySettings.DEFAULT_TOAST_CAPSULE_MAX_CHARS
            post(app, text, effective, iconPath, toastStyleConfig, capsuleChars)
        }
    }

    private suspend fun post(
        app: Context,
        text: String,
        presentation: ToastPresentation,
        iconPath: String?,
        toastStyleConfig: NotificationStyle,
        capsuleChars: Int,
    ) {
        val spec =
            NotificationSpec(
                kind = null,
                channel = NotificationChannelSpec(
                    id = TOAST_CHANNEL_ID,
                    name = app.getString(R.string.toast_prompt_channel_name),
                ),
                notificationId = TOAST_NOTIFICATION_ID,
                content = NotificationContent(
                    title = app.getString(R.string.toast_prompt_title),
                    text = text,
                    capsuleText = text,
                ),
                ongoing = false,
                // Toast 的岛是「一次性提示」：通知栏条目不常驻，但岛本身要以 ongoing 语义投递，
                // 否则 HyperOS 不建大岛（门面会按 ongoing=false 强制关掉自动展开，设置页的
                // 「岛展开 / 3s 收起」就全部失效，实际只剩胶囊）。
                islandOngoing = presentation == ToastPresentation.ISLAND,
                iconPath = iconPath,
                autoCancel = true,
                timeoutSeconds = TOAST_TIMEOUT_SECONDS,
                category = NotificationCategory.STATUS,
                showWhen = false,
                style = toastStyle(presentation, toastStyleConfig, capsuleChars),
            )
        LunoNotifier.get(app).post(spec)
    }

    /** 瞬时提示的显式样式：岛 / 胶囊细节读 Toast 预设，即时反馈不变量仍固定。 */
    private fun toastStyle(
        presentation: ToastPresentation,
        config: NotificationStyle,
        capsuleChars: Int,
    ): NotificationStyle {
        val expand = presentation == ToastPresentation.ISLAND
        return NotificationStyle(
            mode = when (presentation) {
                ToastPresentation.STANDARD -> NotificationMode.STANDARD
                ToastPresentation.LIVE -> NotificationMode.LIVE
                ToastPresentation.ISLAND, ToastPresentation.CAPSULE -> NotificationMode.ISLAND
                ToastPresentation.TOAST -> NotificationMode.STANDARD
            },
            // 岛展开 / 胶囊不展开、3s 自动收起都是即时反馈不变量，覆盖预设里的同名项。
            island = config.island.copy(
                autoExpand = expand,
                expandSeconds = if (expand) config.island.expandSeconds else 0,
                timeoutSeconds = TOAST_TIMEOUT_SECONDS,
            ),
            channel = NotificationChannelStyle(
                // 岛 / 胶囊悬浮态需要高重要级；toast 是即时反馈，固定静音不打扰。
                importance = NotificationChannelImportance.HIGH,
                sound = false,
                vibration = false,
            ),
            capsuleMaxChars = capsuleChars,
            accentColor = config.accentColor,
            icon = config.icon,
            iconPath = config.iconPath,
        )
    }

    private companion object {
        const val TOAST_TIMEOUT_SECONDS = 3
    }
}
