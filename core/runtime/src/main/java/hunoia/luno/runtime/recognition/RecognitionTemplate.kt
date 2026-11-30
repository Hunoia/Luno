package hunoia.luno.runtime.recognition

import hunoia.luno.core.domain.NotificationTemplate

/**
 * 识别模板占位替换：`{value}` / `{rule}` / `{host}`。
 *
 * 通知输出与直执行提示共用这一份，避免两处各写一套 `replace` 后慢慢漂移。
 * 与通用通知模板同一口径：**调用方没提供的占位直接隐藏**；`{host}` 取第一条链接
 * 的域名，没有链接时替换为空串；渲染为空由调用方回退默认文案。
 */
fun resolveRecognitionTemplate(
    template: String,
    item: RecognizedItem,
): String = NotificationTemplate.render(
    template = template,
    fallback = "",
    placeholders = mapOf(
        "value" to item.value,
        "rule" to item.ruleName.ifBlank { item.ruleId },
        "host" to item.urls.firstOrNull()?.let(LinkUrls::hostOf).orEmpty(),
    ),
)
