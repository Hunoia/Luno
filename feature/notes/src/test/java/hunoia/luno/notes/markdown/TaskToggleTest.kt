package hunoia.luno.notes.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 阅读态任务勾选：只翻转任务标记本身，其余源码一字不改。 */
class TaskToggleTest {

    @Test
    fun `unchecked task becomes checked`() {
        assertEquals("- [x] 待办", toggleTaskMarker("- [ ] 待办", paragraphStart = 2))
    }

    @Test
    fun `checked task becomes unchecked`() {
        assertEquals("- [ ] 完成", toggleTaskMarker("- [x] 完成", paragraphStart = 2))
        assertEquals("- [ ] 完成", toggleTaskMarker("- [X] 完成", paragraphStart = 2))
    }

    @Test
    fun `nested task keeps indentation and the rest of the body`() {
        val source = "前言\n\n  - [ ] 子项\n\n结尾"
        val start = source.indexOf("[ ]")
        assertEquals("前言\n\n  - [x] 子项\n\n结尾", toggleTaskMarker(source, start))
    }

    @Test
    fun `non task position returns null`() {
        assertNull(toggleTaskMarker("- 普通列表项", paragraphStart = 2))
        assertNull(toggleTaskMarker("普通段落", paragraphStart = 0))
    }

    @Test
    fun `out of range returns null`() {
        assertNull(toggleTaskMarker("- [ ] a", paragraphStart = 99))
        assertNull(toggleTaskMarker("", 0))
    }
}
