package hunoia.luno.runtime.floatball.inbox

/**
 * 通知黑名单从 [previous] 变为 [next] 时，**新加入**的包名集合。
 *
 * 设置页保存黑名单后，服务用它对已在队列 / 屏上的该应用通知做一次清理（否则拉黑一个
 * 正在弹的 App 看起来「无效」）。纯函数，可 JVM 单测。
 *
 * [previous] 为 null = 首次读取（服务刚起）：不把存量黑名单当「新增」，避免启动即清理。
 */
internal fun addedBlockedPackages(previous: Collection<String>?, next: Collection<String>): Set<String> {
    val prev = previous?.toSet() ?: return emptySet()
    return next.toSet() - prev
}
