package hunoia.luno.bridge.system

import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import hunoia.luno.core.LunoLog

/**
 * 读 `UsageEvents` 里的前台 / 前台服务事件，供耗电曲线画「哪些高耗电应用当时活跃」。
 *
 * 只负责取数 + 翻译事件类型；折叠区间是 [foldUsageEvents] 的纯函数。
 * 需要「使用情况访问」appop；没有权限返回空列表，UI 只画曲线。
 *
 * 为什么向 [sinceMillis] 前多取 [LookbackMs]：`queryEvents` 只给窗口内事件，
 * 如果一个应用在窗口开始前就已在前台，窗口内只有 PAUSE，没有 RESUME，区间会丢。
 * 多取一段再裁到窗口内，可以补上这类跨边界区间。
 *
 * 时间轴事件只回答「活跃」，不回答「耗电」；后台同步 / wakelock 不在 `UsageEvents` 里。
 */
class UsageTimelineReader(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val usageManager = appContext.getSystemService(UsageStatsManager::class.java)

    fun hasUsageAccess(): Boolean = UsageAccess.isGranted(appContext)

    /**
     * 按时间升序返回原始事件；无权限 / 系统异常返回空。
     *
     * `PACKAGE_USAGE_STATS` 是 appop 而不是运行时权限，lint 不认 `hasUsageAccess()` 的
     * 运行时检查，这里显式抑制（与 TrendReminderNotifier 的 MissingPermission 同口径）。
     */
    @SuppressLint("MissingPermission")
    fun readEvents(
        sinceMillis: Long,
        untilMillis: Long,
    ): List<UsageEventPoint> {
        if (!hasUsageAccess()) return emptyList()
        val manager = usageManager ?: return emptyList()
        if (untilMillis <= sinceMillis) return emptyList()
        val queryStart = (sinceMillis - LookbackMs).coerceAtLeast(0L)
        val raw = runCatching { manager.queryEvents(queryStart, untilMillis) }
            .onFailure { LunoLog.w(LOG_TAG, "queryEvents failed: ${it.message}") }
            .getOrNull()
            ?: return emptyList()

        val out = ArrayList<UsageEventPoint>()
        val event = UsageEvents.Event()
        while (raw.hasNextEvent() && out.size < MaxEvents) {
            raw.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg.isBlank()) continue
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventKind.ACTIVITY_RESUMED

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                -> UsageEventKind.ACTIVITY_PAUSED

                UsageEvents.Event.FOREGROUND_SERVICE_START -> UsageEventKind.FOREGROUND_SERVICE_START

                UsageEvents.Event.FOREGROUND_SERVICE_STOP -> UsageEventKind.FOREGROUND_SERVICE_STOP

                else -> continue
            }
            out.add(UsageEventPoint(atMillis = event.timeStamp, packageName = pkg, kind = kind))
        }
        return out
    }

    private companion object {
        /** 向前多取的窗口，覆盖「窗口开始前已在前台」的跨边界区间。 */
        const val LookbackMs = 60L * 60 * 1000

        /** 防御异常 ROM：单次查询最多保留的事件数。 */
        const val MaxEvents = 20_000

        const val LOG_TAG = "UsageTimeline"
    }
}
