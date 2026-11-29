package hunoia.luno.runtime.recognition

/**
 * 识别模板占位替换：`{value}` / `{rule}` / `{host}`。
 *
 * 通知输出与直执行提示共用这一份，避免两处各写一套 `replace` 后慢慢漂移。
 * 未知占位原样保留；`{host}` 取第一条链接的域名，没有链接时替换为空串。
 */
fun resolveRecognitionTemplate(
    template: String,
    item: RecognizedItem,
): String = template
    .replace("{value}", item.value)
    .replace("{rule}", item.ruleName.ifBlank { item.ruleId })
    .replace("{host}", item.urls.firstOrNull()?.let(LinkUrls::hostOf).orEmpty())
