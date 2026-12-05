package hunoia.luno.runtime.floatball

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * 胶囊「打开设置」跳转链路的跨层常量（`:service` 进程 → 主进程）。
 *
 * 胶囊设置页托管在主进程 MainActivity 导航图（`FloatBallNotificationCapsule` /
 * `FloatBallResultCapsule`），服务侧 overlay 拿不到 NavController；复用 `TodoExtras` /
 * `LinkExtras` 模式：服务发显式 Intent 拉起 MainActivity，Activity 写入 app 层的
 * `PendingCapsuleSettings`，导航图消费一次即进对应设置页。
 * 组件名与 extra key 收口于此，避免 feature 层 import app 层。
 */
object CapsuleExtras {

    /** 主界面 Activity（显式组件名，跨进程可用）。 */
    const val ACTIVITY_MAIN = "hunoia.luno.ui.MainActivity"

    /** 打开胶囊设置页（`String`，取值 [TARGET_NOTIFICATION] / [TARGET_RESULT]；存在即触发）。 */
    const val EXTRA_OPEN_CAPSULE_SETTINGS = "hunoia.luno.extra.OPEN_CAPSULE_SETTINGS"

    /** 通知胶囊设置页。 */
    const val TARGET_NOTIFICATION = "notification"

    /** 结果胶囊设置页。 */
    const val TARGET_RESULT = "result"

    /** 拉起 MainActivity 并带上「打开某胶囊设置页」标记；`singleTask` 复用已有实例。 */
    fun openSettingsIntent(context: Context, target: String): Intent = Intent().apply {
        component = ComponentName(context.packageName, ACTIVITY_MAIN)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        putExtra(EXTRA_OPEN_CAPSULE_SETTINGS, target)
    }
}
