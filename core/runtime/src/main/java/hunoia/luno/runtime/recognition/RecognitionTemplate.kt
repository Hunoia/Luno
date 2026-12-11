package hunoia.luno.runtime.recognition

import hunoia.luno.core.domain.NotificationTemplate

/**
 * 识别模板占位替换：`{value}` / `{rule}` / `{host}` / `{1}`…`{9}`。
 *
 * 通知输出与直执行提示共用这一份，避免两处各写一套 `replace` 后慢慢漂移。
 * 与通用通知模板同一口径：**调用方没提供的占位直接隐藏**；`{host}` 取第一条链接
 * 的域名，没有链接时替换为空串；`{n}` 取第 n 个捕获组，不存在的组隐藏。
 * 渲染为空由调用方回退默认文案。
 */
fun resolveRecognitionTemplate(
    template: String,
    item: RecognizedItem,
): String = NotificationTemplate.render(
    template = template,
    fallback = "",
    placeholders = buildMap {
        put("value", item.value)
        put("rule", item.ruleName.ifBlank { item.ruleId })
        put("host", item.urls.firstOrNull()?.let(LinkUrls::hostOf).orEmpty())
        item.groups.forEachIndexed { index, group -> put("${index + 1}", group) }
    },
)
