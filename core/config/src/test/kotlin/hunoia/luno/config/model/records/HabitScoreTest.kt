package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 评分口径（Loop 的 EMA）：连击之外的第二条反馈线。
 *
 * 关键行为是「宽容」——漏一天只衰减一部分，不会清零；次数型习惯按比例给部分分。
 */
class HabitScoreTest {

    private val today = LocalDate.of(2026, 5, 1).toEpochDay()

    @Test
    fun `没有打卡时评分为零`() {
        assertEquals(0.0, habitScore(emptySet(), emptyMap(), 1.0, 1, today), 1e-9)
    }

    @Test
    fun `连续打卡两个月接近满分`() {
        val checks = (0 until 60).map { today - it }.toSet()
        val score = habitScore(checks, emptyMap(), 1.0, 1, today)
        assertTrue("score=$score", score > 0.9)
        assertEquals(HabitScoreLevel.Automatic, habitScoreLevel(score))
    }

    @Test
    fun `漏一天只衰减一部分不会清零`() {
        val checks = (0 until 60).filter { it != 29 }.map { today - it }.toSet()
        val score = habitScore(checks, emptyMap(), 1.0, 1, today)
        assertTrue("score=$score", score in 0.5..0.99)
        val miss = habitScoreDropIfMissed(checks, emptyMap(), 1.0, 1, today)
        assertTrue("drop=$miss", miss > 0.0 && miss < score)
    }

    @Test
    fun `完整遵守每三日计划也能达到高分`() {
        val checks = (0..120 step 3).map { today - it }.toSet()
        val score = habitScore(checks, emptyMap(), 1.0, 3, today)
        assertTrue("score=$score", score > 0.8)
    }

    @Test
    fun `次数型习惯按完成比例给分`() {
        val target = 5.0
        val partial = mapOf(today - 1 to 3.0, today to 3.0)
        val full = (0 until 30).associate { (today - it) to target }
        val partialScore = habitScore(emptySet(), partial, target, 1, today)
        val fullScore = habitScore(emptySet(), full, target, 1, today)
        assertTrue("partial=$partialScore", partialScore > 0.0)
        assertTrue("full=$fullScore partial=$partialScore", fullScore > partialScore)
    }

    @Test
    fun `曲线长度等于窗口且末点等于当前分`() {
        val checks = (0 until 40).map { today - it }.toSet()
        val history = habitScoreHistory(checks, emptyMap(), 1.0, 1, today, days = 30)
        assertEquals(30, history.size)
        assertEquals(today - 29, history.first().first)
        assertEquals(today, history.last().first)
        assertEquals(habitScore(checks, emptyMap(), 1.0, 1, today), history.last().second, 0.02)
    }
}
