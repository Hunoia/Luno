package hunoia.luno.service

/**
 * 无障碍强制重绑的准入判断（纯函数，便于单测）。
 *
 * 重绑 = 写两次 `ENABLED_ACCESSIBILITY_SERVICES` + 系统 unbind→bind，比单纯补 token
 * 重得多。任何一条不满足都不重绑：
 *
 * - 实例已经在 → 不需要；
 * - 没有 `WRITE_SECURE_SETTINGS` → 重绑必失败；
 * - 上一次还在飞 → 不叠加；
 * - 冷却期内 → 不重试。这是「重绑 → 系统绑定是异步的、实例还没回来 → 立刻再重绑」的
 *   秒级风暴闸门。
 */
internal object DaemonRebindPolicy {
    /** 两次强制重绑之间的最小间隔。 */
    const val MIN_INTERVAL_MS = 30_000L

    /** 重绑后等待实例上线的上限（系统 bind 是异步的）。 */
    const val RECOVERY_WAIT_MS = 2_000L

    fun shouldRebind(
        instanceOnline: Boolean,
        hasPermission: Boolean,
        inFlight: Boolean,
        nowMs: Long,
        lastAttemptMs: Long,
    ): Boolean =
        !instanceOnline &&
            hasPermission &&
            !inFlight &&
            (lastAttemptMs == 0L || nowMs - lastAttemptMs >= MIN_INTERVAL_MS)
}
