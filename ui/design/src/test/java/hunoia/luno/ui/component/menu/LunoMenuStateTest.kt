package hunoia.luno.ui.component.menu

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单状态与按压会话（ui-guidelines §4.4.1）：
 * 打开 / 命中（窗口坐标直比较）/ 松手提交 / 禁用与 keepsOpen / 相邻高亮合并。
 */
class LunoMenuStateTest {
    private val itemBounds = Rect(0f, 0f, 200f, 48f)

    private fun LunoMenuState.withItem(
        id: Int = 1,
        bounds: Rect = itemBounds,
        enabled: Boolean = true,
        keepsOpen: Boolean = false,
        onClick: () -> Unit = {},
    ) {
        registerItem(
            id = id,
            boundsInWindow = bounds,
            enabled = { enabled },
            keepsOpen = { keepsOpen },
            onClick = onClick,
        )
    }

    @Test
    fun `open and dismiss keep the anchor for the exit animation`() {
        val state = LunoMenuState()
        state.openAt(Offset(10f, 20f))
        assertTrue(state.isOpen)
        assertEquals(Offset(10f, 20f), state.anchor)

        state.dismiss()
        assertFalse(state.isOpen)
        assertEquals(Offset(10f, 20f), state.anchor)
    }

    @Test
    fun `hit test compares window coordinates directly`() {
        // 菜单不再另开窗口（LunoMenuHost 在窗口根），按下点与行矩形同属窗口坐标，
        // 中间不做任何平移——早期版本的 cardWindowOffset 二次平移就是「点不中」的成因。
        val state = LunoMenuState()
        state.withItem()
        state.press(Offset(50f, 20f))
        assertEquals(1, state.pressedId)
        assertEquals(1, state.release(Offset(180f, 47f)))
        assertNull(state.pressedId)
    }

    @Test
    fun `release outside any row does not commit`() {
        val state = LunoMenuState()
        state.withItem()
        assertNull(state.release(Offset(500f, 500f)))
    }

    @Test
    fun `commit runs the callback and closes a normal item`() {
        val state = LunoMenuState()
        var clicks = 0
        state.withItem(onClick = { clicks++ })
        state.openAt(null)

        state.commit(1)

        assertEquals(1, clicks)
        assertFalse(state.isOpen)
    }

    @Test
    fun `keepsOpen item leaves the menu open`() {
        val state = LunoMenuState()
        var clicks = 0
        state.withItem(keepsOpen = true, onClick = { clicks++ })
        state.openAt(null)

        state.commit(1)

        assertEquals(1, clicks)
        assertTrue(state.isOpen)
    }

    @Test
    fun `disabled item neither commits nor closes`() {
        val state = LunoMenuState()
        var clicks = 0
        state.withItem(enabled = false, onClick = { clicks++ })
        state.openAt(null)

        state.commit(1)

        assertEquals(0, clicks)
        assertTrue(state.isOpen)
    }

    @Test
    fun `unregister removes the row`() {
        val state = LunoMenuState()
        state.withItem()
        state.unregisterItem(1)
        assertNull(state.release(Offset(10f, 10f)))
    }

    @Test
    fun `corner merge squares the side facing a highlighted neighbour`() {
        val state = LunoMenuState()
        state.withItem(id = 1, bounds = Rect(0f, 0f, 200f, 48f))
        state.withItem(id = 2, bounds = Rect(0f, 48f, 200f, 96f))
        state.setHighlighted(1, true)
        state.setHighlighted(2, true)

        assertEquals(MenuCornerMerge(top = false, bottom = true), state.cornerMergeFor(1))
        assertEquals(MenuCornerMerge(top = true, bottom = false), state.cornerMergeFor(2))
    }

    @Test
    fun `corner merge ignores neighbours that are not highlighted`() {
        val state = LunoMenuState()
        state.withItem(id = 1, bounds = Rect(0f, 0f, 200f, 48f))
        state.withItem(id = 2, bounds = Rect(0f, 48f, 200f, 96f))
        state.setHighlighted(1, true)

        assertEquals(MenuCornerMerge(top = false, bottom = false), state.cornerMergeFor(1))
    }

    @Test
    fun `host dismisses the open menu before the window root closes`() {
        val host = LunoMenuHostState()
        val open = LunoMenuState()
        val idle = LunoMenuState()
        host.entries[open] = LunoMenuEntry(LunoMenuScope(open)) { }
        host.entries[idle] = LunoMenuEntry(LunoMenuScope(idle)) { }
        open.openAt(null)

        assertTrue(host.dismissOpen())
        assertFalse(open.isOpen)
        assertFalse(idle.isOpen)

        // 没有打开的菜单：不消费返回键，窗口根继续自己的逻辑。
        assertFalse(host.dismissOpen())
    }
}
