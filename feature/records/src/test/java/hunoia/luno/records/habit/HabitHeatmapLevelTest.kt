package hunoia.luno.records.habit

import org.junit.Assert.assertEquals
import org.junit.Test

/** 完成度 → 1–5 档的回归：热力图深浅只由这一处决定（architecture §7.5）。 */
class HabitHeatmapLevelTest {

    private val day = 100L

    @Test
    fun `day without progress is level zero`() {
        assertEquals(0, habitHeatmapLevel(day, emptySet(), emptyMap(), 1.0))
        assertEquals(0, habitHeatmapLevel(day, emptySet(), mapOf(day to 0.0), 3.0))
        assertEquals(0, habitHeatmapLevel(day, setOf(day + 1), mapOf((day + 1) to 2.0), 3.0))
    }

    @Test
    fun `negative progress counts as none`() {
        assertEquals(0, habitHeatmapLevel(day, emptySet(), mapOf(day to -5.0), 3.0))
    }

    @Test
    fun `target of zero or negative is treated as one`() {
        assertEquals(5, habitHeatmapLevel(day, setOf(day), emptyMap(), 0.0))
        assertEquals(5, habitHeatmapLevel(day, emptySet(), mapOf(day to 1.0), -2.0))
        assertEquals(0, habitHeatmapLevel(day, emptySet(), emptyMap(), 0.0))
    }

    @Test
    fun `checked day is the top level even if a partial count remains`() {
        // checks 优先于 counts：达标后残留的部分次数不该把深色拉浅。
        assertEquals(5, habitHeatmapLevel(day, setOf(day), mapOf(day to 1.0), 5.0))
    }

    @Test
    fun `partial progress rounds to the nearest level`() {
        assertEquals(1, habitHeatmapLevel(day, emptySet(), mapOf(day to 1.0), 5.0))
        assertEquals(2, habitHeatmapLevel(day, emptySet(), mapOf(day to 1.0), 3.0))
        assertEquals(3, habitHeatmapLevel(day, emptySet(), mapOf(day to 2.0), 3.0))
        // 1/2 = 2.5 → 四舍五入到 3。
        assertEquals(3, habitHeatmapLevel(day, emptySet(), mapOf(day to 1.0), 2.0))
        // 2/5 = 2.0 → 2。
        assertEquals(2, habitHeatmapLevel(day, emptySet(), mapOf(day to 2.0), 5.0))
    }

    @Test
    fun `count above target is clamped to the top level`() {
        assertEquals(5, habitHeatmapLevel(day, emptySet(), mapOf(day to 99.0), 3.0))
    }

    @Test
    fun `any progress on a multi-target habit is at least level one`() {
        assertEquals(1, habitHeatmapLevel(day, emptySet(), mapOf(day to 1.0), 1000.0))
    }
}
