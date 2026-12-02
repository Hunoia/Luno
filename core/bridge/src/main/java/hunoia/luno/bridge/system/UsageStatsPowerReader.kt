package hunoia.luno.bridge.system

import android.annotation.SuppressLint
import android.app.usage.UsageStatsManager
import android.content.Context
import hunoia.luno.core.LunoLog

/** 降级路径下单个应用的前台时长估算。 */
data class UsageForegroundEntry(
    val packageName: String,
    /** 上次充满以来的前台总时长（毫秒）。 */
    val foregroundMs: Long,
)

/**
 * 降级路径：没有 Shizuku 时用 usage stats 的前台时长估算耗电。
 *
 * 口径诚实原则（UI 必须跟着这个走）：
 *  - 这里**没有**任何能量计量。前台时长 × 固定系数只是把「用了多久」换算成一个可排序的
 *    数字，用来回答「谁在前台待得久」，不是「谁耗了几毫安时」。
 *  - 系数 [MAH_PER_FOREGROUND_MINUTE] 是经验值，参考同类工具（DrainScope 的 rootless
 *    估算用 ~8 mAh/min）取同量级。不同屏幕亮度 / 负载下偏差很大。
 *  - 因此 UI 上必须标「估算」，且不显示 mAh 绝对值的小数位，避免伪造精度。
 *
 * 需要 `PACKAGE_USAGE_STATS`（appop，用户在「使用情况访问」里手动授予）。
 */
class UsageStatsPowerReader(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val usageManager = appContext.getSystemService(UsageStatsManager::class.java)

    /** 用户是否已授予「使用情况访问」。 */
    fun hasUsageAccess(): Boolean = UsageAccess.isGranted(appContext)

    /**
     * [sinceMillis] 以来各包前台时长，按时长降序。
     *
     * 用 [UsageStatsManager.queryAndAggregateUsageStats] 按任意起止聚合，窗口 = 调用方给的
     * 放电会话起点（拿不到会话时调用方回退 24h），不再固定查「近 7 天」——
     * 否则无 Shizuku 时列表口径会与「自上次充电」文案对不上。
     *
     * 无权限 / 系统无数据时返回空列表（调用方据此显示授权提示，而不是空表）。
     */
    fun readForegroundSince(sinceMillis: Long): List<UsageForegroundEntry> {
        if (!hasUsageAccess()) return emptyList()
        val manager = usageManager ?: return emptyList()
        val now = System.currentTimeMillis()
        val fallbackStart = now - WINDOW_MS
        val start = sinceMillis.takeIf { it in 1L until now } ?: fallbackStart

        // MissingPermission 是库模块误报：权限在 :app 的 manifest 声明（appop），
        // 上面 hasUsageAccess() 已把门，runCatching 兜住授权被中途撤掉的竞态。
        @SuppressLint("MissingPermission")
        val stats =
            runCatching {
                manager.queryAndAggregateUsageStats(start, now)
            }.onFailure {
                LunoLog.w(LOG_TAG, "queryAndAggregateUsageStats failed: ${it.message}")
            }.getOrNull()
                .orEmpty()

        return stats.values
            .asSequence()
            .mapNotNull { stat ->
                val pkg = stat.packageName
                val total = stat.totalTimeInForeground
                if (pkg.isNullOrBlank() || total <= 0L) null else UsageForegroundEntry(pkg, total)
            }
            .sortedByDescending { it.foregroundMs }
            .toList()
    }

    /** 前台时长 → 估算 mAh。系数是经验值，见类注释。 */
    fun estimateMah(foregroundMs: Long): Float = (foregroundMs / 60_000f) * MAH_PER_FOREGROUND_MINUTE

    private companion object {
        const val WINDOW_MS = 7L * 24 * 60 * 60 * 1000

        /**
         * 每分钟前台 ≈ 8 mAh。与 DrainScope 的 rootless 估算同量级。
         * 这是**排序用的经验系数**，不是测量结果；改它只会整体缩放，不改变排名。
         */
        const val MAH_PER_FOREGROUND_MINUTE = 8f

        const val LOG_TAG = "UsageStatsPower"
    }
}
