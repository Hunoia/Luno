package hunoia.luno.ui.component.menu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单落位与命中（ui-guidelines §4.4.1）的纯函数单测：
 * 按压点下方 / 翻转上方 / 横向夹取 / 滚动后的命中。
 */
class MenuGeometryTest {
    private val window = Size(400f, 800f)
    private val margin = 16f
    private val gap = 4f

    @Test
    fun `fits below the press point`() {
        val position = menuCardPosition(
            press = Offset(100f, 100f),
            card = Size(200f, 300f),
            window = window,
            marginPx = margin,
            gapPx = gap,
        )
        assertEquals(Offset(100f, 104f), position)
    }

    @Test
    fun `flips above when there is no room below`() {
        val position = menuCardPosition(
            press = Offset(100f, 600f),
            card = Size(200f, 300f),
            window = window,
            marginPx = margin,
            gapPx = gap,
        )
        // above = 600 - 4 - 300 = 296
        assertEquals(Offset(100f, 296f), position)
    }

    @Test
    fun `clamps x to the right margin`() {
        val position = menuCardPosition(
            press = Offset(380f, 100f),
            card = Size(200f, 300f),
            window = window,
            marginPx = margin,
            gapPx = gap,
        )
        assertEquals(400f - 200f - margin, position.x)
    }

    @Test
    fun `clamps x to the left margin`() {
        val position = menuCardPosition(
            press = Offset(4f, 100f),
            card = Size(200f, 300f),
            window = window,
            marginPx = margin,
            gapPx = gap,
        )
        assertEquals(margin, position.x)
    }

    @Test
    fun `card taller than the window sticks to the top margin`() {
        val position = menuCardPosition(
            press = Offset(100f, 600f),
            card = Size(200f, 800f),
            window = window,
            marginPx = margin,
            gapPx = gap,
        )
        assertEquals(margin, position.y)
    }

    @Test
    fun `resolves the row under the finger`() {
        val rows = mapOf(
            1 to Rect(0f, 0f, 100f, 48f),
            2 to Rect(0f, 48f, 100f, 96f),
        )
        assertEquals(1, resolveMenuRow(rows, Offset(50f, 0f)))
        assertEquals(2, resolveMenuRow(rows, Offset(50f, 48f)))
        assertNull(resolveMenuRow(rows, Offset(50f, 200f)))
    }

    @Test
    fun `adjacent rows do not both match the boundary`() {
        val rows = mapOf(
            1 to Rect(0f, 0f, 100f, 48f),
            2 to Rect(0f, 48f, 100f, 96f),
        )
        val matches = rows.filterValues { it.contains(Offset(50f, 48f)) }
        assertEquals(1, matches.size)
        assertTrue(2 in matches)
    }

    @Test
    fun `corner merge squares the side that touches a highlighted neighbour`() {
        val rows = mapOf(
            1 to Rect(0f, 0f, 100f, 48f),
            2 to Rect(0f, 48f, 100f, 96f),
            3 to Rect(0f, 96f, 100f, 144f),
        )
        val highlighted = setOf(1, 2, 3)
        assertEquals(
            MenuCornerMerge(top = false, bottom = true),
            menuCornerMerge(rows.getValue(1), rows, 1) { it in highlighted },
        )
        // 中间行两侧都贴高亮：四角全直。
        assertEquals(
            MenuCornerMerge(top = true, bottom = true),
            menuCornerMerge(rows.getValue(2), rows, 2) { it in highlighted },
        )
        assertEquals(
            MenuCornerMerge(top = true, bottom = false),
            menuCornerMerge(rows.getValue(3), rows, 3) { it in highlighted },
        )
    }

    @Test
    fun `corner merge does not cross a gap`() {
        val rows = mapOf(
            1 to Rect(0f, 0f, 100f, 48f),
            2 to Rect(0f, 56f, 100f, 104f),
        )
        val merge = menuCornerMerge(rows.getValue(1), rows, 1) { true }
        assertFalse(merge.top)
        assertFalse(merge.bottom)
    }

    @Test
    fun `corner merge requires horizontal overlap`() {
        val rows = mapOf(
            1 to Rect(0f, 0f, 100f, 48f),
            2 to Rect(200f, 48f, 300f, 96f),
        )
        val merge = menuCornerMerge(rows.getValue(1), rows, 1) { true }
        assertFalse(merge.bottom)
    }

    @Test
    fun `opening press does not count as a carry before the slop`() {
        // 卡片盖住按点时，抬手不能把手指底下那一项选掉（ui-guidelines §4.4.1）。
        val origin = Offset(100f, 100f)
        assertFalse(menuPressMoved(origin, Offset(104f, 104f), slopPx = 8f))
        // 刚好等于 slop 也不算：判定是严格大于。
        assertFalse(menuPressMoved(origin, Offset(108f, 100f), slopPx = 8f))
        assertTrue(menuPressMoved(origin, Offset(120f, 100f), slopPx = 8f))
    }
}
