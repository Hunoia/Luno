package hunoia.luno.runtime

import android.content.Context
import hunoia.luno.R
import hunoia.luno.core.domain.ActionFailure
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.extension.ExecuteEnvironment
import hunoia.luno.core.extension.ExecuteMessages
import hunoia.luno.runtime.gesture.GestureHost

/**
 * 执行口端口在 `:app` 的实现。
 *
 * `:feature:execute` 只声明契约（catalog / factory / messages / environment），
 * 知识留在各自的归属层：动作目录在 `:feature:actions`、文案与资源在 `:app`、
 * 宿主能力在 [GestureHost]。
 */

/** 三态反馈文案：资源留在 `:app`，执行口只拿本地化后的字符串。 */
class LunoExecuteMessages(private val context: Context) : ExecuteMessages {
    override fun failureText(reason: ActionFailure): String = context.getString(
        when (reason) {
            ActionFailure.InvalidParameter -> R.string.toast_invalid_parameter
            ActionFailure.ExecutionFailed -> R.string.toast_execution_failed
            ActionFailure.PermissionDenied -> R.string.toast_permission_denied
            ActionFailure.Unsupported -> R.string.toast_unsupported_action
            ActionFailure.NoForegroundApp -> R.string.toast_no_foreground_app
        },
    )

    override fun capabilityText(capability: Capability): String = context.getString(
        when (capability) {
            Capability.Accessibility -> hunoia.luno.gridpanel.R.string.toast_accessibility_required
            Capability.Shizuku -> hunoia.luno.actions.R.string.toast_shizuku_required
            Capability.None -> R.string.toast_execution_failed
        },
    )

    override fun showToast(text: String) = hunoia.luno.bridge.ui.showActionToast(text)
}

/** 宿主能力：直接转发 [GestureHost]，执行口不 import 宿主实现。 */
class LunoExecuteEnvironment(private val host: GestureHost) : ExecuteEnvironment {
    override val appContext: Context get() = host.context.applicationContext
    override fun currentPackageName(): String? = host.getCurrentAppForWindow().takeIf { it.isNotBlank() }
}
