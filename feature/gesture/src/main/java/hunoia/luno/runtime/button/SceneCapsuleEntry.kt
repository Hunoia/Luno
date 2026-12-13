package hunoia.luno.runtime.button

import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.runtime.core.GestureRuntimeState
/**
 * 条件期间显示的收起态胶囊（一条命中场景 → 一条）。
 *
 * [text] 是**未渲染**的模板（含 `{app}` / `{screen}`），由展示侧在出现时渲染；
 * [clickAction] 为空 = 只显示，点按无动作。
 */
data class SceneCapsuleEntry(
    val profileId: String,
    val text: String,
    val clickAction: StoredAction?,
)

/**
 * 当前应显示的收起态胶囊：命中集合的**持续态**投影，不是进入 / 退出边缘。
 *
 * 与显隐求值共用同一份 [VisibilityProfile.matches]（应用 + 界面 AND、场景启用、总闸开）；
 * 与「最后命中生效」无关——多条命中就多条，由展示侧合并成一个收起圆。
 *
 * 空文案例外：文案为空的胶囊等于一个没有信息的圆，直接跳过（编辑页本来就要求启用时必填）。
 */
fun activeSceneCapsules(
    gestureEnabled: Boolean,
    visibility: ButtonVisibilitySettings,
    state: GestureRuntimeState?,
): List<SceneCapsuleEntry> {
    if (!gestureEnabled || state == null) return emptyList()
    return visibility.profiles.mapNotNull { profile ->
        val capsule = profile.capsule
        if (!profile.enabled || capsule == null || capsule.text.isBlank() || !profile.matches(state)) {
            return@mapNotNull null
        }
        SceneCapsuleEntry(
            profileId = profile.id,
            text = capsule.text,
            clickAction = capsule.clickAction,
        )
    }
}
