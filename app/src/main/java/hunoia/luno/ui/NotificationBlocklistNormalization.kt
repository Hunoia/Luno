package hunoia.luno.ui

/**
 * 通知胶囊黑名单的裸包名归一 + 去重。
 *
 * 历史数据里条目曾按「最近应用」格式存成 `pkg#userId`，而通知侧只能拿到裸包名；
 * 同应用不同 userId 归一后会重复，这里一并去重。放在 UI 层是因为设置页只负责展示 /
 * 回写裸包名，运行时的匹配归一在 `:feature:floatball` 的 `normalizeBlockedPackage`。
 */
internal fun normalizeNotificationBlocklist(entries: List<String>): List<String> = entries.map { hunoia.luno.core.domain.barePackageName(it) }.distinct()
