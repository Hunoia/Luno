package hunoia.luno.ui.component.sheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import hunoia.luno.ui.navigation.AppPicker
import hunoia.luno.ui.navigation.LocalNavController
import hunoia.luno.ui.navigation.PendingAppPicker

/**
 * `AppPickerSlot` 的唯一实现：把请求翻译成应用选择器。
 *
 * 页面只声明「要选应用」，插槽形状在 `:ui:design`，具体选择器在 `:app`。
 * 统一走全屏导航路由 [AppPicker]（[RecentAppsBlocklistScreen]，最近应用黑名单同款），
 * 因此带统一页面切换动画；按 [AppPickerRequest.confirmOnSelect] 切交互：
 * 多选（底栏保存确认）与单选（点行即确认返回，无保存）都是同一页。
 *
 * 请求（含 lambda 回调）经 [PendingAppPicker] 进程内回传——导航参数不可序列化 lambda。
 */
@Composable
fun NavigatingAppPicker(request: AppPickerRequest) {
    val navController = LocalNavController.current
    LaunchedEffect(Unit) {
        PendingAppPicker.set(request)
        navController.navigate(AppPicker) { launchSingleTop = true }
    }
}
