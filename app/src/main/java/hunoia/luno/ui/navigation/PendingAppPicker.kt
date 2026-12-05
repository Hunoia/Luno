package hunoia.luno.ui.navigation

import hunoia.luno.ui.component.sheet.AppPickerRequest

/**
 * 待打开的 [AppPicker] 选择请求（主进程内）。
 *
 * 调用方在 `:feature` 模块、经 [hunoia.luno.ui.component.sheet.NavigatingAppPicker] 写入，
 * `AppPicker` 路由组合时读一次。用进程内 holder 而不是导航参数：请求里是 lambda
 * （[AppPickerRequest.onConfirm] / [onSelect]），不可序列化。
 */
object PendingAppPicker {
    private var pending: AppPickerRequest? = null

    fun set(value: AppPickerRequest) {
        pending = value
    }

    fun consume(): AppPickerRequest? = pending.also { pending = null }
}
