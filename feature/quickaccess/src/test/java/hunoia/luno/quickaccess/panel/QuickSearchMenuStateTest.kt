package hunoia.luno.quickaccess.panel

import hunoia.luno.quickaccess.query.clipResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单槽位的两个语义：结果 / 历史互斥；「点外部收起 + 同一次抬手」不得把菜单重开。
 */
class QuickSearchMenuStateTest {
    private var now = 0L
    private val menu = QuickSearchMenuState { now }
    private val first = clipResult("first")
    private val second = clipResult("second")

    @Test
    fun `result and history share one slot`() {
        menu.openResult(first)
        assertEquals(first, menu.result)
        assertNull(menu.history)

        menu.openHistory("query")
        assertEquals("query", menu.history)
        assertNull("历史菜单打开时结果菜单必须收起", menu.result)

        menu.openResult(second)
        assertNull(menu.history)
        assertEquals(second, menu.result)
    }

    @Test
    fun `reopening the same anchor right after dismiss is swallowed`() {
        menu.openResult(first)
        now = 100L
        menu.dismiss()
        assertFalse(menu.isOpen)

        // 同一次点击的 up 会再触发锚点 onClick：窗口期内同键吞掉，三点才是开关。
        now = 200L
        menu.openResult(first)
        assertFalse(menu.isOpen)

        // 窗口过期后可以正常重开。
        now = 501L
        menu.openResult(first)
        assertTrue(menu.isOpen)
    }

    @Test
    fun `dismissing one anchor does not block another`() {
        menu.openResult(first)
        now = 10L
        menu.dismiss()
        now = 20L
        menu.openResult(second)
        assertEquals(second, menu.result)
    }

    @Test
    fun `history anchors are suppressed independently`() {
        menu.openHistory("hello")
        now = 10L
        menu.dismiss()
        now = 20L
        menu.openHistory("hello")
        assertFalse(menu.isOpen)
        menu.openHistory("other")
        assertEquals("other", menu.history)
    }

    @Test
    fun `clear does not suppress the next open`() {
        menu.openResult(first)
        now = 10L
        menu.clear()
        now = 20L
        menu.openResult(first)
        assertEquals(first, menu.result)
    }
}
