package hunoia.luno.floatball.settings.alert

import android.content.Context
import hunoia.luno.bridge.ui.showToast

/**
 * 动效设置页共用的轻量反馈：短 Toast，不写通知、不依赖预设。
 *
 * 走 `bridge.ui.showToast` 单口（architecture §8.3 第 2 条），不自建 Toast。
 */
@Suppress("UNUSED_PARAMETER")
internal fun showAlertSettingsToast(context: Context, text: String) {
    showToast(text)
}
