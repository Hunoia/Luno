package hunoia.luno.records.habit

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 点阵几何的唯一映射回归（architecture §7.5）：内置历史部件与桌面部件必须同列数、同点径。 */
class HabitGridGeometryTest {

    private fun assertDp(expected: Float, actual: Dp) {
        assertEquals(expected, actual.value, 0.01f)
    }

    private fun assertSp(expected: Float, actual: Float) {
        assertEquals(expected, actual, 0.01f)
    }

    @Test
    fun `typical size yields eight columns and four rows`() {
        val geometry = habitGridGeometry(innerWidth = 300.dp, innerHeight = 200.dp, titleHeight = 20.dp)
        assertEquals(8, geometry.cols)
        assertEquals(4, geometry.rows)
        assertDp(37.5f, geometry.cellWidth)
        // 可用高 = 200 - 20 - 6 = 174dp，均分 4 行。
        assertDp(43.5f, geometry.cellHeight)
        assertSp(9f, geometry.dateSizeSp)
    }

    @Test
    fun `columns clamp between three and eight at the exact boundaries`() {
        assertEquals(3, habitGridGeometry(10.dp, 200.dp).cols)
        // 22dp × 3 = 66dp 刚好 3 列；再窄 0.1dp 也仍是 3 列（下限兜底）。
        assertEquals(3, habitGridGeometry(66.dp, 200.dp).cols)
        // 22dp × 4 = 88dp 才到 4 列。
        assertEquals(3, habitGridGeometry(87.9.dp, 200.dp).cols)
        assertEquals(4, habitGridGeometry(88.dp, 200.dp).cols)
        assertEquals(7, habitGridGeometry(175.9.dp, 200.dp).cols)
        assertEquals(8, habitGridGeometry(176.dp, 200.dp).cols)
        assertEquals(8, habitGridGeometry(2000.dp, 200.dp).cols)
    }

    @Test
    fun `rows clamp between one and four based on the height left after the title`() {
        // 可用高 = innerHeight - 20 - 6；30dp 一行。
        assertEquals(1, habitGridGeometry(200.dp, 55.9.dp).rows)
        assertEquals(1, habitGridGeometry(200.dp, 56.dp).rows)
        assertEquals(2, habitGridGeometry(200.dp, 86.dp).rows)
        assertEquals(4, habitGridGeometry(200.dp, 146.dp).rows)
        assertEquals(4, habitGridGeometry(200.dp, 5000.dp).rows)
    }

    @Test
    fun `default title height is the shared title constant`() {
        assertEquals(
            habitGridGeometry(200.dp, 200.dp, HabitTitleHeight),
            habitGridGeometry(200.dp, 200.dp),
        )
    }

    @Test
    fun `degenerate input never produces zero or negative cells`() {
        // 高度比标题还矮：网格区按 20dp 兜底，至少 1 行（这里正好 20dp 高）。
        val flat = habitGridGeometry(200.dp, 0.dp)
        assertEquals(1, flat.rows)
        assertDp(20f, flat.cellHeight)
        // 宽度为 0：仍 3 列，格宽按 12dp 兜底（宁可溢出也不画成一条线）。
        val thin = habitGridGeometry(0.dp, 200.dp)
        assertEquals(3, thin.cols)
        assertDp(12f, thin.cellWidth)
        assertSp(6f, thin.dateSizeSp)
    }

    @Test
    fun `date size scales with cell width and clamps between six and nine sp`() {
        assertSp(6f, habitGridGeometry(0.dp, 200.dp).dateSizeSp)
        // 格宽 22dp（66dp / 3 列）→ 6.16sp。
        assertSp(6.16f, habitGridGeometry(66.dp, 200.dp).dateSizeSp)
        assertSp(9f, habitGridGeometry(300.dp, 200.dp).dateSizeSp)
    }

    @Test
    fun `dot size follows the smaller of width and height limits`() {
        // 格 22 × 30dp：宽度上限 18.7dp；日期 9dp 时高度上限 30 - 9 - 2 = 19dp → 取宽。
        val compact = habitGridGeometry(66.dp, 56.dp)
        assertDp(18.7f, compact.dotSize(dateTextHeight = 9.dp))
        // 日期文本更高时高度上限变成短板：30 - 24 - 2 = 4dp。
        assertDp(4f, compact.dotSize(dateTextHeight = 24.dp))
    }

    @Test
    fun `dot size is capped at thirty two and floored at four regardless of input`() {
        val huge = habitGridGeometry(2000.dp, 5000.dp)
        val compact = habitGridGeometry(66.dp, 56.dp)
        // 格宽 250dp × 0.85 = 212dp，封顶 32dp。
        assertDp(32f, huge.dotSize(dateTextHeight = 0.dp))
        // 日期文本比整格还高：点径不会变成 0 或负数。
        assertDp(4f, compact.dotSize(dateTextHeight = 999.dp))
        // 负的文本高度不会把点撑过 32dp 上限。
        assertDp(32f, huge.dotSize(dateTextHeight = (-50).dp))
        // 格高足够时，点径 = min(宽上限 32dp, 高上限 = 1243.5 - 1000 - 2)。
        assertDp(32f, huge.dotSize(dateTextHeight = 1000.dp))
    }

    @Test
    fun `dot always fits inside its cell for every supported size`() {
        val widths = listOf(0.dp, 40.dp, 66.dp, 120.dp, 200.dp, 400.dp)
        val heights = listOf(0.dp, 56.dp, 100.dp, 200.dp)
        for (width in widths) {
            for (height in heights) {
                val geometry = habitGridGeometry(width, height)
                val dot = geometry.dotSize(dateTextHeight = 10.dp)
                assertTrue("dot $dot exceeds width in $geometry", dot <= geometry.cellWidth)
                assertTrue("dot $dot exceeds height in $geometry", dot <= geometry.cellHeight)
            }
        }
    }
}
