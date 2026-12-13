package hunoia.luno.runtime

import android.os.SystemClock
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.core.domain.ActionRequest
import hunoia.luno.core.domain.DispatchOrigin
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.extension.ExecuteCall

/**
 * 显隐场景边缘动作 → 统一执行口的触发侧入口。
 *
 * 幂等键 = 场景 + 方向 + 触发时刻 + 输出标识。同一边缘一次可能提交多条动作，
 * 标识（`a0` / `a1`）保证它们不互相撞键；同一条输出重放仍复用原意图语义。
 *
 * 胶囊不在这里：它是条件期间显示的收起态（见 [hunoia.luno.runtime.button.activeSceneCapsules]），
 * 不走执行口。放在独立文件：`GestureCoordinator` 有文件体量棘轮，且这里就是架构 §1.3 允许的
 * 「触发侧产出意图」构造点，`ActionBoundaryTest` 白名单随之登记。
 */
internal fun dispatchSceneOutput(
    submit: (ExecuteCall) -> Unit,
    profile: VisibilityProfile,
    enter: Boolean,
    action: StoredAction,
    keySuffix: String,
) {
    val fireMs = SystemClock.uptimeMillis()
    submit(
        ExecuteCall(
            request = ActionRequest(
                stored = action,
                origin = DispatchOrigin.SCENE,
                idempotencyKey = "scene:${profile.id}:${if (enter) "enter" else "exit"}:$fireMs:$keySuffix",
            ),
        ),
    )
}
