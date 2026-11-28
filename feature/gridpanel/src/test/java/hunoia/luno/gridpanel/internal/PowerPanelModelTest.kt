package hunoia.luno.gridpanel.internal

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerPanelModelTest {

    @Test
    fun `4x2 gives the whole content area to the chart`() {
        val m = powerPanelMetrics(width = 291.dp, height = 137.dp, isGridItem = true)
        assertFalse(m.showSummary)
        assertTrue(m.showEstimateInHeader)
        // 137 - 标题 54（口径 + 预计两行）- 间距 4 = 79
        assertEquals(79f, m.chartHeight.value, 0.1f)
        assertEquals(13, m.chartColumns)
        // 图表 79dp：(79 - 24) / 16 = 3 行图标
        assertEquals(3, m.iconsPerColumn)
        assertTrue(m.showTime)
        assertEquals(1.5f, m.lineWidth.value, 0.01f)
    }

    @Test
    fun `4x3 keeps two rows worth of height out of the chart`() {
        val m = powerPanelMetrics(width = 291.dp, height = 214.dp, isGridItem = true)
        assertTrue(m.showSummary)
        // 214 - 36 - 4 - 18 - 4 = 152；152 - 两行 72 = 80
        assertEquals(80f, m.chartHeight.value, 0.1f)
        assertEquals(3, m.iconsPerColumn)
        assertFalse(m.showEstimateInHeader)
    }

    @Test
    fun `4x4 clamps the chart and leaves the rest to the list`() {
        val m = powerPanelMetrics(width = 291.dp, height = 291.dp, isGridItem = true)
        assertTrue(m.showSummary)
        // 291 - 36 - 4 - 18 - 4 = 229；229 - 72 超过上限，夹到 104。
        assertEquals(104f, m.chartHeight.value, 0.1f)
        assertEquals(4, m.iconsPerColumn)
        assertTrue(m.showTime)
    }

    @Test
    fun `2x2 keeps only the mini curve`() {
        val m = powerPanelMetrics(width = 130.dp, height = 130.dp, isGridItem = true)
        assertFalse(m.showSummary)
        assertEquals(0, m.chartColumns)
        assertEquals(0, m.iconsPerColumn)
        assertFalse(m.showSource)
        assertFalse(m.showEstimateInHeader)
        assertTrue(m.showRangeLabel)
        // 130 - 36 - 4 = 90，放不下两行，整块给图表。
        assertEquals(90f, m.chartHeight.value, 0.1f)
    }

    @Test
    fun `full page portrait keeps a 150dp chart and all rows scrollable`() {
        val m = powerPanelMetrics(width = 311.dp, height = 603.dp, isGridItem = false)
        assertTrue(m.fullPage)
        assertTrue(m.showSummary)
        assertEquals(150f, m.chartHeight.value, 0.1f)
        assertEquals(14, m.chartColumns)
        assertEquals(5, m.iconsPerColumn)
        assertTrue(m.showAxisLabels)
        assertTrue(m.showGridLines)
        assertTrue(m.showBreakdown)
        assertTrue(m.showCapacity)
        assertFalse(m.showEstimateInHeader)
        assertEquals(2f, m.lineWidth.value, 0.01f)
    }

    @Test
    fun `full page landscape shrinks the chart and keeps the list`() {
        val m = powerPanelMetrics(width = 288.dp, height = 346.dp, isGridItem = false)
        assertTrue(m.showSummary)
        assertEquals(110f, m.chartHeight.value, 0.1f)
        assertEquals(4, m.iconsPerColumn)
        assertTrue(m.showAxisLabels)
        // 110dp 有轴标签，但不够画 25/50/75 参考线。
        assertFalse(m.showGridLines)
        assertTrue(m.showCapacity)
    }

    @Test
    fun `short full page still leaves room for the list`() {
        val m = powerPanelMetrics(width = 311.dp, height = 200.dp, isGridItem = false)
        assertTrue(m.showSummary)
        // 200 - 36 - 4 - 18 - 4 = 138；138 - 两行 72 = 66
        assertEquals(66f, m.chartHeight.value, 0.1f)
        assertFalse(m.showAxisLabels)
        assertFalse(m.showGridLines)
        assertEquals(2, m.iconsPerColumn)
    }

    @Test
    fun `narrow tall tile drops the summary instead of squeezing it`() {
        val m = powerPanelMetrics(width = 130.dp, height = 214.dp, isGridItem = true)
        assertFalse(m.showSummary)
        assertFalse(m.showEstimateInHeader)
        assertEquals(0, m.chartColumns)
        // 214 - 36 - 4 = 174；174 - 72 = 102
        assertEquals(102f, m.chartHeight.value, 0.1f)
    }

    @Test
    fun `three column tile keeps the header but not the summary`() {
        val m = powerPanelMetrics(width = 214.dp, height = 291.dp, isGridItem = true)
        assertFalse(m.showSummary)
        assertTrue(m.showSource)
        assertEquals(9, m.chartColumns)
        assertEquals(4, m.iconsPerColumn)
        assertEquals(104f, m.chartHeight.value, 0.1f)
    }

    @Test
    fun `icon columns follow a 22dp pitch`() {
        assertEquals(13, powerPanelMetrics(291.dp, 214.dp, isGridItem = true).chartColumns)
        assertEquals(14, powerPanelMetrics(311.dp, 603.dp, isGridItem = false).chartColumns)
        assertEquals(9, powerPanelMetrics(214.dp, 291.dp, isGridItem = true).chartColumns)
        assertEquals(8, powerPanelMetrics(180.dp, 291.dp, isGridItem = true).chartColumns)
        // 窄于 180dp 不画图标：列距再小也只剩图标本身。
        assertEquals(0, powerPanelMetrics(176.dp, 291.dp, isGridItem = true).chartColumns)
    }

    @Test
    fun `grid budgets keep the header and chart inside the tile`() {
        listOf(
            291.dp to 137.dp,
            291.dp to 214.dp,
            291.dp to 291.dp,
            130.dp to 130.dp,
            130.dp to 214.dp,
            214.dp to 291.dp,
        ).forEach { (width, height) ->
            val m = powerPanelMetrics(width, height, isGridItem = true)
            val fixed = m.headerHeight +
                PowerSectionGap +
                m.summaryHeight +
                (if (m.summaryHeight > 0.dp) PowerSectionGap else 0.dp)
            assertTrue(
                "$width x $height chart=" + m.chartHeight,
                fixed.value + m.chartHeight.value <= height.value + 0.1f,
            )
            assertTrue("$width x $height chart too tall", m.chartHeight.value <= 104f)
        }
    }
}
