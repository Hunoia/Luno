package hunoia.luno.runtime.floatball

import android.content.Context
import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.runtime.button.SceneCapsuleText
import hunoia.luno.runtime.button.activeSceneCapsules
import hunoia.luno.runtime.core.GestureRuntimeState
import hunoia.luno.runtime.floatball.inbox.CapsuleSlot
import hunoia.luno.runtime.floatball.inbox.SceneCapsuleSpec

/**
 * 条件胶囊的展示编排：命中场景 → 收起态胶囊。
 *
 * 只做投影：求值在 `:feature:gesture-runtime` 的 [activeSceneCapsules]，渲染在 [SceneCapsuleText]，
 * 状态机在 [CapsuleSlot.syncSceneCapsules]。放在独立文件，避免 `FloatBallService` 继续变胖
 * （文件体量棘轮）。
 */
internal class SceneCapsulePresenter(
    private val context: Context,
    private val slot: () -> CapsuleSlot,
) {
    fun refresh(
        gestureEnabled: Boolean,
        visibility: ButtonVisibilitySettings,
        state: GestureRuntimeState?,
    ) {
        val specs = activeSceneCapsules(gestureEnabled, visibility, state).map { entry ->
            SceneCapsuleSpec(
                profileId = entry.profileId,
                text = SceneCapsuleText.render(context, state, entry.text),
                clickAction = entry.clickAction,
            )
        }
        slot().syncSceneCapsules(specs)
    }
}
