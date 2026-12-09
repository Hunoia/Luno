package hunoia.luno.runtime.floatball

import android.app.ActivityOptions
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi

/**
 * 通知点击的启动参数：目标页一律全屏，不被 PI 自带的 freeform 窗口模式带走。
 *
 * 通知胶囊在 `:service`（overlay 窗口）里把通知自己的 `PendingIntent` 带到前台发送。
 * `pi.send(..., options = null)` 会让系统沿用 PI 创建方（通知应用 / 小米推送 / XSpace）
 * 塞进 `ActivityOptions` 的启动参数；部分通知带 `windowingMode = freeform`，于是点击后
 * 打开的是正确页面，但落在小窗里。这里显式写入全屏窗口模式，覆盖 PI 自带窗口参数。
 */
internal object NotificationOpenLaunch {

    /** `ActivityOptions(Bundle)` 读取的窗口模式键；AOSP 与 MIUI/HyperOS 都认这个 key。 */
    const val KEY_WINDOWING_MODE = "android.activity.windowingMode"

    /** 全屏窗口模式。 */
    const val WINDOWING_MODE_FULLSCREEN = 1

    /** SDK 36：可见时才允许后台启动，比一直允许的旧档更严格。 */
    private const val SDK_TIRAMISU_VISIBLE = 36

    /**
     * 发送通知 `PendingIntent` 的启动参数：全屏 + 对应的 BAL 授权档位。
     */
    fun pendingIntentOptions(): Bundle {
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            applyBalMode(options, Build.VERSION.SDK_INT)
        }
        return options.toBundle().apply { putInt(KEY_WINDOWING_MODE, WINDOWING_MODE_FULLSCREEN) }
    }

    /** 把 BAL 档位写进 options；调用方已用 [Build.VERSION_CODES.UPSIDE_DOWN_CAKE] 守卫。 */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun applyBalMode(options: ActivityOptions, sdk: Int) {
        pendingIntentBalMode(sdk)?.let { options.setPendingIntentBackgroundActivityStartMode(it) }
    }

    /**
     * 跳板自身启动参数：同样全屏，避免跳板先被 ROM 塞进 freeform 再让目标继承小窗。
     */
    fun trampolineOptions(): Bundle = ActivityOptions.makeBasic()
        .toBundle()
        .apply { putInt(KEY_WINDOWING_MODE, WINDOWING_MODE_FULLSCREEN) }

    /**
     * 发送 `PendingIntent` 时允许的后台启动档位。
     *
     * Android 14 起发送 PI 必须显式授权；Android 16 起改用更严格的「可见才允许」。
     * 低于 34 不需要该档位，返回 null。
     */
    fun pendingIntentBalMode(sdk: Int = Build.VERSION.SDK_INT): Int? = when {
        sdk >= SDK_TIRAMISU_VISIBLE -> ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
        sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        else -> null
    }
}
