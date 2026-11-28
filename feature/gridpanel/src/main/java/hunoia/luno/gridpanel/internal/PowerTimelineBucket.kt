package hunoia.luno.gridpanel.internal

import hunoia.luno.bridge.system.UsageInterval

/**
 * 一个时段列：该时段内**活跃**的高耗电应用。
 *
 * 候选集由整段耗电排名决定（不是前台时长），列内只回答「谁当时在前台 / 有前台服务」；
 * 不携带桶内 mAh，避免把分摊模型伪装成实测。
 */
internal data class PowerTimelineBucket(
    val startMillis: Long,
    val endMillis: Long,
    val apps: List<PowerRow>,
)

/** 一个时间段 `[startMillis, endMillis)`：图表的一列。 */
internal data class PowerBucketWindow(
    val startMillis: Long,
    val endMillis: Long,
)

/** 时段格上限：超过这个数图标会挤成一片（列距 22dp 时最多 14 列）。 */
internal const val MaxTimelineBuckets = 14

/**
 * 时段长度阶梯（毫秒）：15 分钟到 24 小时。
 *
 * 只从这些整档里选，避免出现「9.3 小时 / 6 = 1.55 小时/格」这种由像素宽度除出来的粒度——
 * 同一段范围在不同尺寸的部件里应该得到同样的「每格多久」。
 */
private val BucketLadderMs = longArrayOf(
    15L * 60 * 1000,
    30L * 60 * 1000,
    60L * 60 * 1000,
    2L * 60 * 60 * 1000,
    3L * 60 * 60 * 1000,
    4L * 60 * 60 * 1000,
    6L * 60 * 60 * 1000,
    8L * 60 * 60 * 1000,
    12L * 60 * 60 * 1000,
    24L * 60 * 60 * 1000,
)

/**
 * 在不超过 [maxColumns] 格的前提下，能取到的最细整档时段。
 *
 * 例：24 小时 + 12 列 → 每格 2 小时；9 小时会话 + 12 列 → 每格 1 小时；
 * 24 小时 + 8 列 → 每格 3 小时。范围超过 14 天时退到 24 小时/格，不再细分。
 */
internal fun powerBucketDuration(spanMs: Long, maxColumns: Int): Long {
    if (spanMs <= 0L) return 0L
    val columns = maxColumns.coerceIn(1, MaxTimelineBuckets)
    return BucketLadderMs.firstOrNull { bucket ->
        (spanMs + bucket - 1) / bucket <= columns
    } ?: BucketLadderMs.last()
}

/**
 * 从 [rangeEnd] 往回切等长时段；最旧的一格不足一档时按 [rangeStart] 裁剪。
 *
 * 右对齐（贴着「现在」）而不是左对齐：最新一格时长恒定，窗口右滑时只有最旧一格在变；
 * 左对齐会让每一格都跟着 `now` 每分钟整体挪一次。
 */
internal fun powerBucketWindows(
    rangeStart: Long,
    rangeEnd: Long,
    bucketMs: Long,
): List<PowerBucketWindow> {
    if (bucketMs <= 0L || rangeEnd <= rangeStart) return emptyList()
    val out = ArrayList<PowerBucketWindow>()
    var end = rangeEnd
    while (end > rangeStart && out.size < MaxTimelineBuckets) {
        val start = (end - bucketMs).coerceAtLeast(rangeStart)
        out.add(PowerBucketWindow(startMillis = start, endMillis = end))
        end = start
    }
    out.reverse()
    return out
}

/**
 * 把 [intervals] 落到 [windows] 里，并从 [candidates] 中选出每格活跃的应用。
 *
 * 规则：
 *  - 候选按整段耗电降序（同耗电按列表稳定键），每格最多 [maxAppsPerBucket] 个；
 *  - 区间与格半开相交（`start < windowEnd && end > windowStart`）才算活跃；
 *  - 没有 usage 事件 / 时段为空 / 上限为 0 → 空列表，图表只画曲线。
 *
 * 候选是整段 top 耗电应用，不是该格耗电排名——Android 没有分桶 mAh，这是刻意的诚实口径。
 */
internal fun buildPowerTimelineBuckets(
    windows: List<PowerBucketWindow>,
    candidates: List<PowerRow>,
    intervals: List<UsageInterval>,
    maxAppsPerBucket: Int,
): List<PowerTimelineBucket> {
    if (windows.isEmpty() || intervals.isEmpty() || maxAppsPerBucket <= 0) return emptyList()

    val ranked = candidates
        .filter { it.packageName.isNotBlank() }
        .sortedWith(
            compareByDescending<PowerRow> { it.powerMah }
                .thenBy { it.stableKey },
        )
    if (ranked.isEmpty()) return emptyList()

    val byPackage = intervals.groupBy { it.packageName }

    return windows.map { window ->
        val apps = ranked.asSequence()
            .filter { row ->
                byPackage[row.packageName]?.any { interval ->
                    interval.startMillis < window.endMillis && interval.endMillis > window.startMillis
                } == true
            }
            .take(maxAppsPerBucket)
            .toList()
        PowerTimelineBucket(
            startMillis = window.startMillis,
            endMillis = window.endMillis,
            apps = apps,
        )
    }
}
