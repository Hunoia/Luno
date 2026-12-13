package hunoia.luno.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import hunoia.luno.R
import hunoia.luno.action.model.actions.ActionDeepLink
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.core.LunoLog
import hunoia.luno.domain.AppGraph
import hunoia.luno.domain.action.ActionLibrary
import hunoia.luno.domain.tune.TuneConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 外部调用入口：`luno://action/{entryId}`。
 * 透明、无 UI，解析出动作库条目后交给 :service 分发；找不到条目或服务未就绪时给提示。
 * 入口对外导出，受「外部调用」开关约束（[hunoia.luno.config.model.ExternalActionLinkSettings]，默认关）。
 */
class ActionDeepLinkActivity : ComponentActivity() {
    private companion object {
        const val TAG = "ActionDeepLink"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        val entryId = ActionDeepLink.entryId(uri)
        val inlineAction = ActionDeepLink.action(uri)
        // 外部入口是信任边界：默认关闭，内联动作另需许可（architecture §1.5）。
        val external = TuneConfig.latestAdvanced().externalActionLink
        val allowed = external.allows(inline = inlineAction != null)
        LunoLog.i(TAG, "external action link: allowed=$allowed inline=${inlineAction != null} referrer=$referrer entry=$entryId")
        lifecycleScope.launch {
            if (!allowed) {
                showToast(
                    if (external.enabled) R.string.action_deep_link_inline_disabled else R.string.action_deep_link_disabled,
                )
                finish()
                return@launch
            }
            val action =
                inlineAction ?: entryId?.let { id ->
                    ActionLibrary
                        .getSettings()
                        .entries
                        .firstOrNull { it.id == id }
                        ?.storedAction
                }
            when {
                action == null -> {
                    showToast(R.string.action_deep_link_not_found)
                }

                !dispatchWithRetry(action) -> {
                    showToast(hunoia.luno.design.R.string.dispatch_service_not_ready)
                }
            }
            finish()
        }
    }

    /** App.onCreate 的 bindService 是异步的，首次联动可能还没连上，短轮询兜一下。 */
    private suspend fun dispatchWithRetry(action: hunoia.luno.core.domain.StoredAction): Boolean {
        // 同一次外部调用只生成一个键：超时后重试复用，避免 :service 收到两次执行两次。
        val idempotencyKey = "deeplink:${java.util.UUID.randomUUID()}"
        repeat(10) {
            if (AppGraph.runtime.dispatch(action, idempotencyKey = idempotencyKey)) return true
            delay(100)
        }
        return false
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
