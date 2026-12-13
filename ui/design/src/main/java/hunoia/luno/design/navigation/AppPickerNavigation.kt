package hunoia.luno.design.navigation

import androidx.navigation.NavController
import hunoia.luno.ui.component.sheet.AppPickerRequest

/**
 * 非组合期打开应用选择器：点击回调里直接调用。
 *
 * [NavigatingAppPicker] 只能在组合期调用（它本身是 `@Composable`）；设置页的
 * 「选择应用」回调是普通 lambda，走这里。
 */
fun NavController.openAppPicker(request: AppPickerRequest) {
    PendingAppPicker.set(request)
    navigate(AppPicker) { launchSingleTop = true }
}
