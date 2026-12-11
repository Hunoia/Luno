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
    ) + (1..5).map { index ->
        NotificationPlaceholder("$index", groupLabelRes(index))
    }

    private fun groupLabelRes(index: Int): Int = when (index) {
        1 -> R.string.recognition_placeholder_group_1
        2 -> R.string.recognition_placeholder_group_2
        3 -> R.string.recognition_placeholder_group_3
        4 -> R.string.recognition_placeholder_group_4
        else -> R.string.recognition_placeholder_group_5
    }
}
