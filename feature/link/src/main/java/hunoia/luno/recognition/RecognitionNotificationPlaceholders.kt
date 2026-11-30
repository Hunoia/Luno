package hunoia.luno.recognition

import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.link.R

/**
 * 识别通知 / 直执行提示可用的模板占位。
 *
 * 由调用方（识别模块）声明，设置页只取这份清单；token 与 [RecognitionNotifier] /
 * 直执行模板的实际替换键保持一致。
 */
object RecognitionNotificationPlaceholders {
    val placeholders: List<NotificationPlaceholder> = listOf(
        NotificationPlaceholder("value", R.string.recognition_placeholder_value),
        NotificationPlaceholder("rule", R.string.recognition_placeholder_rule),
        NotificationPlaceholder("host", R.string.recognition_placeholder_host),
    )
}
