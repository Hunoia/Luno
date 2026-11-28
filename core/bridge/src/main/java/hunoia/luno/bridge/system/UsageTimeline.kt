package hunoia.luno.bridge.system

/**
 * 一次前台 / 前台服务状态的原始事件（`UsageEvents` 的纯数据投影）。
 *
 * 读取层只负责把 Android 事件翻成这个结构；折叠成区间是纯函数，
 * 放在 [foldUsageEvents] 里方便对着合成事件单测。
 */
data class UsageEventPoint(
    val atMillis: Long,
    val packageName: String,
    val kind: UsageEventKind,
)

/** 与 `UsageEvents.Event` 对应的四类事件；其余类型（通知、配置变化…）与耗电时间轴无关。 */
enum class UsageEventKind {
    ACTIVITY_RESUMED,
    ACTIVITY_PAUSED,
    FOREGROUND_SERVICE_START,
    FOREGROUND_SERVICE_STOP,
}

/** 一段已闭合的活跃区间；前台与前台服务分开，UI 只关心「是否活跃」。 */
data class UsageInterval(
    val packageName: String,
    val startMillis: Long,
    val endMillis: Long,
    val kind: UsageActivityKind,
)

enum class UsageActivityKind { FOREGROUND, FOREGROUND_SERVICE }

/**
 * 把事件折叠成区间。口径：
 *  - 同一包在前台再次 RESUME 视为上一段结束（多窗口下系统可能连发两次）；
 *  - 前台服务按计数处理，多个服务并存时只在最后一个停止时闭合；
 *  - 窗口结束时仍未闭合的区间截到 [untilMillis]；
 *  - 区间先裁到 `[sinceMillis, untilMillis]`，零长度 / 越界丢弃；
 *  - 事件按时间升序处理（读取层已排序，这里再兜一次）。
 *
 * 这些区间只说明「应用当时在前台 / 有前台服务」，不包含后台同步、wakelock 或能量，
 * 上层不能把它们说成「该时段的耗电」。
 */
fun foldUsageEvents(
    events: List<UsageEventPoint>,
    sinceMillis: Long,
    untilMillis: Long,
): List<UsageInterval> {
    if (untilMillis <= sinceMillis) return emptyList()
    val out = ArrayList<UsageInterval>()
    val foregroundStart = HashMap<String, Long>()
    val serviceStart = HashMap<String, Long>()
    val serviceCount = HashMap<String, Int>()

    fun emit(pkg: String, start: Long, end: Long, kind: UsageActivityKind) {
        val clippedStart = start.coerceAtLeast(sinceMillis)
        val clippedEnd = end.coerceAtMost(untilMillis)
        if (clippedEnd > clippedStart) {
            out.add(UsageInterval(pkg, clippedStart, clippedEnd, kind))
        }
    }

    events.sortedBy { it.atMillis }.forEach { event ->
        val pkg = event.packageName
        if (pkg.isBlank()) return@forEach
        val at = event.atMillis.coerceIn(sinceMillis, untilMillis)
        when (event.kind) {
            UsageEventKind.ACTIVITY_RESUMED -> {
                foregroundStart.put(pkg, at)?.let { previous -> emit(pkg, previous, at, UsageActivityKind.FOREGROUND) }
            }

            UsageEventKind.ACTIVITY_PAUSED -> {
                foregroundStart.remove(pkg)?.let { start -> emit(pkg, start, at, UsageActivityKind.FOREGROUND) }
            }

            UsageEventKind.FOREGROUND_SERVICE_START -> {
                val count = (serviceCount[pkg] ?: 0) + 1
                serviceCount[pkg] = count
                if (count == 1) serviceStart[pkg] = at
            }

            UsageEventKind.FOREGROUND_SERVICE_STOP -> {
                val count = ((serviceCount[pkg] ?: 0) - 1).coerceAtLeast(0)
                if (count == 0) {
                    serviceCount.remove(pkg)
                    serviceStart.remove(pkg)?.let { start ->
                        emit(pkg, start, at, UsageActivityKind.FOREGROUND_SERVICE)
                    }
                } else {
                    serviceCount[pkg] = count
                }
            }
        }
    }

    foregroundStart.forEach { (pkg, start) -> emit(pkg, start, untilMillis, UsageActivityKind.FOREGROUND) }
    serviceStart.forEach { (pkg, start) -> emit(pkg, start, untilMillis, UsageActivityKind.FOREGROUND_SERVICE) }
    return out.sortedWith(compareBy({ it.startMillis }, { it.packageName }, { it.kind.ordinal }))
}
