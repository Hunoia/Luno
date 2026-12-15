package hunoia.luno.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 每日定时的纯计算回归：目标时刻跨日、刚好命中、越界收敛。
 *
 * 这条计算决定「下一次备份什么时候跑」，算错会让用户设了 03:00 却在别的时间执行。
 */
class AutoBackupScheduleTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun millis(
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun `target later today returns today's delay`() {
        val now = millis(11, 8, 1, 30)
        val delay = AutoBackupSchedule.nextRunDelayMillis(3 * 60, now, zone)
        assertEquals(90 * 60 * 1000L, delay)
    }

    @Test
    fun `target already passed rolls to tomorrow`() {
        val now = millis(11, 8, 4, 0)
        val delay = AutoBackupSchedule.nextRunDelayMillis(3 * 60, now, zone)
        assertEquals(23 * 60 * 60 * 1000L, delay)
    }

    @Test
    fun `exactly at target rolls to the next day`() {
        val now = millis(11, 8, 3, 0)
        val delay = AutoBackupSchedule.nextRunDelayMillis(3 * 60, now, zone)
        assertEquals(24 * 60 * 60 * 1000L, delay)
    }

    @Test
    fun `midnight target crosses correctly`() {
        val now = millis(11, 8, 23, 30)
        val delay = AutoBackupSchedule.nextRunDelayMillis(0, now, zone)
        assertEquals(30 * 60 * 1000L, delay)
    }

    @Test
    fun `out of range minutes are coerced instead of throwing`() {
        val now = millis(11, 8, 1, 30)
        // 负数收敛到 00:00，越上界收敛到 23:59。
        assertEquals(
            AutoBackupSchedule.nextRunDelayMillis(0, now, zone),
            AutoBackupSchedule.nextRunDelayMillis(-90, now, zone),
        )
        assertEquals(
            AutoBackupSchedule.nextRunDelayMillis(23 * 60 + 59, now, zone),
            AutoBackupSchedule.nextRunDelayMillis(99_999, now, zone),
        )
        assertTrue(AutoBackupSchedule.nextRunDelayMillis(99_999, now, zone) > 0)
    }
}
