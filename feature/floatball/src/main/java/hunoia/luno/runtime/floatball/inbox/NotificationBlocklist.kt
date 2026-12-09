package hunoia.luno.runtime.floatball.inbox

/**
 * 通知黑名单匹配（纯函数，可 JVM 单测）。
 *
 * 历史数据里，通知黑名单曾被「最近应用黑名单」那套 UI 存成 `pkg#userId`（如 `com.a#0`），
 * 而通知侧只能拿到裸包名。这里统一按**裸包名**比较，兼容旧格式，避免「设置了还弹」。
 */

/** 把黑名单条目归一成裸包名：`com.a#0` → `com.a`（无 `#` 时原样返回）。 */
internal fun normalizeBlockedPackage(entry: String): String = hunoia.luno.core.domain.barePackageName(entry)

/** 该包是否被黑名单挡住：任一条目归一后等于 [packageName]。 */
internal fun blocklistBlocks(blocklist: Collection<String>, packageName: String): Boolean = blocklist.any { normalizeBlockedPackage(it) == packageName }
