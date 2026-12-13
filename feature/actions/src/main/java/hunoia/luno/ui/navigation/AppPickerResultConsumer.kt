package hunoia.luno.ui.navigation.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import hunoia.luno.design.navigation.LocalNavController
import hunoia.luno.ui.component.sheet.APP_PICKER_RESULT_PACKAGES
import hunoia.luno.ui.component.sheet.APP_PICKER_RESULT_USER_ID
import hunoia.luno.ui.component.sheet.AppPickerResult

/**
 * 消费 [AppPicker] 路由回传的选择结果：进页 / 从选择器返回时各检查一次。
 *
 * 选择器是独立导航路由（统一页面切换动画）：它 push 上来时本页组合被销毁，
 * [hunoia.luno.ui.component.sheet.AppPickerRequest] 回调里写的**局部草稿状态**（`remember`）
 * 随之失效。所以结果经**调用方 entry** 的 `SavedStateHandle` 回传——本组合恢复后从这里读一次，
 * 再落到（可跨销毁存取的）草稿上。entry 作用域保证不串页：谁开的、谁读、读完即清。
 *
 * @param resultKey 与 [hunoia.luno.ui.component.sheet.AppPickerRequest.resultKey] 对应；
 *   同页多个选择器时用不同 key 各取各的结果。
 */
@Composable
fun ConsumeAppPickerResult(
    resultKey: String = APP_PICKER_RESULT_PACKAGES,
    onResult: (AppPickerResult) -> Unit,
) {
    val entry = LocalNavController.current.currentBackStackEntry
    LaunchedEffect(Unit) {
        val sh = entry?.savedStateHandle ?: return@LaunchedEffect
        val packages = sh.get<List<String>>(resultKey) ?: return@LaunchedEffect
        val userId = sh.get<Int>(APP_PICKER_RESULT_USER_ID)?.takeIf { it >= 0 }
        sh.remove<List<String>>(resultKey)
        sh.remove<Int>(APP_PICKER_RESULT_USER_ID)
        onResult(AppPickerResult(packages, userId))
    }
}
