package hunoia.luno.floatball.settings.alert

import android.content.Context
import android.widget.Toast

/** 动效设置页共用的轻量反馈：短 Toast，不写通知、不依赖预设。 */
internal fun showAlertSettingsToast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
