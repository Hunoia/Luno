package hunoia.luno.config.model.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHistoryTest {
    private fun sample(
        at: Long,
        level: Int,
        status: BatteryPowerStatus = BatteryPowerStatus.DISCHARGING,
    ) = BatterySample(atMillis = at, levelPct = level, status = status)

    @Test
    fun `appends and keeps chronological order`() {
        val history =
            BatteryHistory()
                .appended(sample(1_000L, 80))
                .appended(sample(2_000L, 79))
        assertEquals(listOf(80, 79), history.samples.map { it.levelPct })
        assertEquals(79, history.latest?.levelPct)
    }

    @Test
    fun `same level and status inside the debounce window is dropped`() {
        val history = BatteryHistory().appended(sample(1_000L, 80))
        val next = history.appended(sample(1_000L + BatterySampleMinIntervalMs - 1, 80))
        assertEquals(1, next.samples.size)
    }

    @Test
    fun `level change bypasses the debounce window`() {
        val history = BatteryHistory().appended(sample(1_000L, 80))
        val next = history.appended(sample(1_001L, 79))
        assertEquals(2, next.samples.size)
    }

    @Test
    fun `status change bypasses the debounce window`() {
        val history = BatteryHistory().appended(sample(1_000L, 80, BatteryPowerStatus.DISCHARGING))
        val next = history.appended(sample(1_001L, 80, BatteryPowerStatus.CHARGING))
        assertEquals(2, next.samples.size)
        assertEquals(BatteryPowerStatus.CHARGING, next.latest?.status)
    }

    @Test
    fun `screen state change bypasses the debounce window`() {
        val history =
            BatteryHistory().appended(BatterySample(1_000L, 80, BatteryPowerStatus.DISCHARGING, screenOn = true))
        // 同电量同状态、且间隔远小于去抖窗口，但屏幕态变了 → 必须留下亮/灭屏标记。
        val next =
            history.appended(BatterySample(1_050L, 80, BatteryPowerStatus.DISCHARGING, screenOn = false))
        assertEquals(2, next.samples.size)
        assertEquals(false, next.latest?.screenOn)
    }

    @Test
    fun `clock rollback still inserts in order`() {
        val history =
            BatteryHistory()
                .appended(sample(10_000L, 80))
                .appended(sample(5_000L, 81))
        assertEquals(listOf(81, 80), history.samples.map { it.levelPct })
        assertTrue(history.samples[0].atMillis <= history.samples[1].atMillis)
    }

    @Test
    fun `samples older than the retention window are pruned`() {
        val now = 10L * BatteryHistoryRetentionMs
        val history =
            BatteryHistory()
                .appended(sample(now - BatteryHistoryRetentionMs - 1, 90), now = now)
                .appended(sample(now, 80), now = now)
        assertEquals(1, history.samples.size)
        assertEquals(80, history.samples.single().levelPct)
    }

    @Test
    fun `sample count is capped`() {
        var history = BatteryHistory()
        repeat(10) { index ->
            history =
                history.appended(
                    sample(index.toLong() * 1_000L, index.coerceAtMost(100)),
                    maxSamples = 3,
                )
        }
        assertEquals(3, history.samples.size)
        assertEquals(listOf(7, 8, 9), history.samples.map { it.levelPct })
    }

    @Test
    fun `sample normalizes level and invalid power`() {
        val normalized = BatterySample(1L, 140, powerMw = Float.NaN).normalized()
        assertEquals(100, normalized.levelPct)
        assertEquals(null, normalized.powerMw)
    }

    @Test
    fun `since filters by timestamp`() {
        val history =
            BatteryHistory()
                .appended(sample(1_000L, 80))
                .appended(sample(2_000L, 79))
                .appended(sample(3_000L, 78))
        assertEquals(listOf(79, 78), history.since(2_000L).map { it.levelPct })
    }

    @Test
    fun `charging keeps the previous session and unplug starts a new one`() {
        val start = 1_000L
        val history = BatteryHistory().appended(sample(start, 100))
        assertEquals(ChargeSession(start, 100), history.session)

        val charging = history.appended(sample(start + 10_000L, 100, BatteryPowerStatus.CHARGING))
        assertEquals(ChargeSession(start, 100), charging.session)

        // 拔电瞬间可能先来一条 UNKNOWN；它不能把「充电后的新会话」弄丢。
        val unknown = charging.appended(
            sample(start + 15_000L, 100, BatteryPowerStatus.UNKNOWN),
        )
        val unplugged = unknown.appended(
            sample(start + 20_000L, 99, BatteryPowerStatus.DISCHARGING),
        )
        assertEquals(ChargeSession(start + 20_000L, 99), unplugged.session)
    }

    @Test
    fun `a level jump after an unobserved charge starts a new session`() {
        val start = 1_000L
        val history = BatteryHistory().appended(sample(start, 100))
        val drained = history.appended(sample(start + 10_000L, 60))
        assertEquals(ChargeSession(start, 100), drained.session)

        // 中间没有任何 CHARGING 采样（服务没起来），但电量从 60 跳到 100。
        val recharged = drained.appended(sample(start + 20_000L, 100))
        assertEquals(ChargeSession(start + 20_000L, 100), recharged.session)
    }

    @Test
    fun `unknown status keeps the session`() {
        val start = 1_000L
        val history = BatteryHistory().appended(sample(start, 90))
        val unknown = history.appended(sample(start + 1_000L, 90, BatteryPowerStatus.UNKNOWN))
        assertEquals(ChargeSession(start, 90), unknown.session)
    }

    @Test
    fun `screen-on remaining hours uses screen-on discharge rate`() {
        val start = 1_000_000L
        val session = ChargeSession(start, 100)
        val hour = 3_600_000L
        // 亮屏 10 小时：100 → 80（掉 20%），亮屏速率 2%/h；剩 80% → 约 40 小时。
        val samples = (0..10).map { h ->
            BatterySample(
                atMillis = start + h * hour,
                levelPct = 100 - h * 2,
                status = BatteryPowerStatus.DISCHARGING,
                screenOn = true,
            )
        }
        assertEquals(
            40f,
            estimateScreenOnRemainingHours(
                samples = samples,
                session = session,
                currentLevelPct = 80,
                nowMillis = start + 10 * hour,
            )!!,
            0.01f,
        )
    }

    @Test
    fun `screen-off intervals do not contribute to screen-on rate`() {
        val start = 1_000_000L
        val session = ChargeSession(start, 100)
        val hour = 3_600_000L
        // [0,5h) 亮屏掉 10%（2%/h），之后息屏。亮屏速率只看这段，剩 90% → 45 小时。
        val samples = listOf(
            BatterySample(start, 100, BatteryPowerStatus.DISCHARGING, screenOn = true),
            BatterySample(start + 5 * hour, 90, BatteryPowerStatus.DISCHARGING, screenOn = false),
            BatterySample(start + 10 * hour, 75, BatteryPowerStatus.DISCHARGING, screenOn = false),
        )
        assertEquals(
            45f,
            estimateScreenOnRemainingHours(
                samples = samples,
                session = session,
                currentLevelPct = 90,
                nowMillis = start + 10 * hour,
            )!!,
            0.01f,
        )
    }

    @Test
    fun `screen-on estimate refuses insufficient no-drop and charging windows`() {
        val start = 1_000_000L
        val session = ChargeSession(start, 100)
        val hour = 3_600_000L
        // 亮屏样本不足 30 分钟 → null。
        val short = listOf(
            BatterySample(start, 100, BatteryPowerStatus.DISCHARGING, screenOn = true),
            BatterySample(start + 10 * 60_000L, 99, BatteryPowerStatus.DISCHARGING, screenOn = true),
        )
        assertEquals(null, estimateScreenOnRemainingHours(short, session, 99, start + 10 * 60_000L))
        // 全息屏 → null。
        val screenOff = listOf(
            BatterySample(start, 100, BatteryPowerStatus.DISCHARGING, screenOn = false),
            BatterySample(start + 10 * hour, 80, BatteryPowerStatus.DISCHARGING, screenOn = false),
        )
        assertEquals(null, estimateScreenOnRemainingHours(screenOff, session, 80, start + 10 * hour))
        // 旧样本 screenOn=null 不参与 → null。
        val legacy = listOf(
            BatterySample(start, 100, BatteryPowerStatus.DISCHARGING),
            BatterySample(start + 10 * hour, 80, BatteryPowerStatus.DISCHARGING),
        )
        assertEquals(null, estimateScreenOnRemainingHours(legacy, session, 80, start + 10 * hour))
        // 充电中不推。
        val onScreen = (0..10).map { h ->
            BatterySample(start + h * hour, 100 - h * 2, BatteryPowerStatus.DISCHARGING, screenOn = true)
        }
        assertEquals(
            null,
            estimateScreenOnRemainingHours(onScreen, session, 80, start + 10 * hour, BatteryPowerStatus.CHARGING),
        )
        // 无会话 / 电量越界。
        assertEquals(null, estimateScreenOnRemainingHours(onScreen, null, 80, start + 10 * hour))
        assertEquals(null, estimateScreenOnRemainingHours(onScreen, session, 140, start + 10 * hour))
    }

    @Test
    fun `derived session picks the last discharge run`() {
        val history = BatteryHistory(
            samples = listOf(
                sample(1_000L, 100),
                sample(2_000L, 90),
                sample(3_000L, 100, BatteryPowerStatus.CHARGING),
                sample(4_000L, 100),
                sample(5_000L, 95),
            ),
        )
        assertEquals(ChargeSession(4_000L, 100), history.derivedSession())
    }

    @Test
    fun `derived session splits on an unobserved charge level jump`() {
        val history = BatteryHistory(
            samples = listOf(
                sample(1_000L, 100),
                sample(2_000L, 60),
                sample(3_000L, 100),
                sample(4_000L, 95),
            ),
        )
        assertEquals(ChargeSession(3_000L, 100), history.derivedSession())
    }

    @Test
    fun `derived session is null without a discharge sample`() {
        val history = BatteryHistory(
            samples = listOf(
                sample(1_000L, 100, BatteryPowerStatus.CHARGING),
                sample(2_000L, 100, BatteryPowerStatus.FULL),
            ),
        )
        assertEquals(null, history.derivedSession())
    }
}
