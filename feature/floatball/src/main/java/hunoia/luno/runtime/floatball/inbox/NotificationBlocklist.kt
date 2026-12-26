package hunoia.luno.runtime.floatball.inbox

/**
 * 通知黑名单匹配（纯函数，可 JVM 单测）。
 *
 * 通知黑名单由应用选择器按裸包名写入，通知侧也只拿得到裸包名，直接精确比较即可。
 */

/** 该包是否被黑名单挡住。 */
internal fun blocklistBlocks(blocklist: Collection<String>, packageName: String): Boolean = blocklist.contains(packageName)
