package hunoia.luno.core.backup

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 定时自动备份的纯调度计算（不碰 WorkManager，可在纯 JVM 验证）。
 *
 * 口径是「每天在本地墙钟的某个时刻执行一次」：入队时用 [nextRunDelayMillis] 把首次执行
 * 推到下一个目标时刻，之后交给 24h 周期任务。WorkManager 不保证精确时刻，Doze / 省电
 * 策略只会把它推后，因此 UI 文案用「约 HH:mm」。
 */
object AutoBackupSchedule {
    /**
     * 距离**下一次** [timeOfDayMinutes]（自 00:00 起的分钟数）的毫秒数，恒 > 0。
     *
     * 刚好落在目标时刻时取次日，避免入队瞬间就触发一次「今天已过」的执行。
     * 越界输入先收敛到 0..1439，与读取侧 `AutoBackupSettings.coerced` 同一口径。
     * DST 跳变由 [ZonedDateTime] 按当地规则解析（不存在的时刻顺延、重复时刻取前者）。
     */
    fun nextRunDelayMillis(
        timeOfDayMinutes: Int,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val minutes = timeOfDayMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val target = LocalTime.of(minutes / 60, minutes % 60)
        var next = ZonedDateTime.of(now.toLocalDate(), target, zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next.toInstant().toEpochMilli() - nowMillis
    }

    private const val MINUTES_PER_DAY = 24 * 60
}
