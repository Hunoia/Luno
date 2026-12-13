package hunoia.luno.ui.navigation.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.design.navigation.LocalNavController

/**
 * 消费「只挑一个动作」路由回传的结果（显隐场景的胶囊点击动作）。
 *
 * 与 [ConsumeAppPickerResult] 同一口径：选择页是独立导航路由，push 时本页组合被销毁，
 * 结果写在**调用方 entry** 的 `SavedStateHandle`（JSON），本组合恢复后读一次、读完即清。
 *
 * @param resultKey 选择页 `ActionSelect.pickActionResultKey` 的目标键；同页多个选择器用不同键。
 */
@Composable
fun ConsumePickedAction(
    resultKey: String,
    onResult: (StoredAction) -> Unit,
) {
    val entry = LocalNavController.current.currentBackStackEntry
    LaunchedEffect(resultKey) {
        val savedState = entry?.savedStateHandle ?: return@LaunchedEffect
        val json = savedState.get<String>(resultKey) ?: return@LaunchedEffect
        savedState.remove<String>(resultKey)
        runCatching { JsonSerializer.decodeFromString<StoredAction>(json) }
            .getOrNull()
            ?.let(onResult)
    }
}
