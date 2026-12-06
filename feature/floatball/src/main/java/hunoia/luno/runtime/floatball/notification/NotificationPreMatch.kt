package hunoia.luno.runtime.floatball.notification

import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.core.domain.NotificationPulse
import hunoia.luno.runtime.recognition.RecognizedItem

/**
 * settle 前的规则匹配结果：settle 后通知内容与规则表都没变就直接复用，避免同一条通知扫两遍。
 *
 * 从 `FloatBallService` 抽出，服务侧只负责「算一次 / 按内容指纹与规则快照决定是否复用」。
 */
internal data class NotificationPreMatch(
    val pulse: NotificationPulse,
    val settings: RecognitionSettings,
    val items: List<RecognizedItem>,
)
