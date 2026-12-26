package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.ZoneId

/**
 * 一个字段的派生统计。纯函数，供列表 / 详情 / 部件共用。
 *
 * 「较 7 天前」相对**今天**：取 `day <= today − 7` 的最后一条；若最新一条本身已经
 * 是 7 天前的数据，则没有「最近值 vs 7 天前」的意义，返回 null。不再拿最后一条
 * 记录的前 7 天冒充。
 */
@Keep
data class EntryFieldStats(
    val latest: Double?,
    val latestAtMillis: Long?,
    val deltaFromPrevious: Double?,
    val deltaFromSevenDays: Double?,
    val average: Double?,
    val min: Double?,
    val max: Double?,
    val sampleCount: Int,
) {
    val hasData: Boolean get() = sampleCount > 0
}

/**
 * 计算一个字段的统计。
 *
 * [todayEpochDay] 是本地日期的 epochDay，用于 7 天基线；统计范围由调用方先过滤
 * （详情页跟随范围 chip，中心卡片传全部）。
 */
fun entryFieldStats(
    samples: List<EntrySample>,
    todayEpochDay: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): EntryFieldStats {
    if (samples.isEmpty()) {
        return EntryFieldStats(
            latest = null,
            latestAtMillis = null,
            deltaFromPrevious = null,
            deltaFromSevenDays = null,
            average = null,
            min = null,
            max = null,
            sampleCount = 0,
        )
    }
    val ordered = samples.sortedBy { it.atMillis }
    val latest = ordered.last()
    val previous = ordered.getOrNull(ordered.lastIndex - 1)
    val latestDay = epochDayOf(latest.atMillis, zone)
    val baseline7 = baselineFor(ordered, todayEpochDay - 7, latestDay, zone)
    val values = ordered.map { it.value }
    return EntryFieldStats(
        latest = latest.value,
        latestAtMillis = latest.atMillis,
        deltaFromPrevious = previous?.let { latest.value - it.value },
        deltaFromSevenDays = baseline7?.let { latest.value - it.value },
        average = values.average(),
        min = values.minOrNull(),
        max = values.maxOrNull(),
        sampleCount = ordered.size,
    )
}

/** 序列在 [day] 及之前最后一条的基准；最新一条已经早于 cutoff 时不拿它自己当基线。 */
private fun baselineFor(
    samples: List<EntrySample>,
    cutoffDay: Long,
    latestDay: Long,
    zone: ZoneId,
): EntrySample? {
    if (latestDay <= cutoffDay) return null
    return samples.lastOrNull { epochDayOf(it.atMillis, zone) <= cutoffDay }
}
