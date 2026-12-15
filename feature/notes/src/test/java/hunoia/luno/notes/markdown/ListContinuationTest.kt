package hunoia.luno.notes.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 回车续列表的纯逻辑：前缀续行、有序递增、空项退出、非列表行不处理。 */
class ListContinuationTest {

    /** 单行正文 + 末尾换行：换行下标即第一个 `\n`。 */
    private fun continueAt(line: String): ListContinuation.Edit? {
        val text = "$line\n"
        return ListContinuation.onNewline(text, text.indexOf('\n'))
    }

    @Test
    fun `unordered item continues with the same bullet`() {
        assertEquals(ListContinuation.Edit(4, 4, "- ", 6), continueAt("- 一"))
        assertEquals(ListContinuation.Edit(6, 6, "  * ", 10), continueAt("  * 二"))
    }

    @Test
    fun `ordered item continues with the next number`() {
        assertEquals(ListContinuation.Edit(5, 5, "2. ", 8), continueAt("1. 一"))
        assertEquals(ListContinuation.Edit(5, 5, "4) ", 8), continueAt("3) 三"))
    }

    @Test
    fun `task item continues unchecked`() {
        // 已勾选的旧项不复制勾选态：新行固定 `- [ ] `。
        assertEquals(ListContinuation.Edit(9, 9, "- [ ] ", 15), continueAt("- [x] 完成"))
        assertEquals(ListContinuation.Edit(9, 9, "- [ ] ", 15), continueAt("- [ ] 待办"))
    }

    @Test
    fun `empty item exits the list by removing prefix and newline`() {
        assertEquals(ListContinuation.Edit(0, 3, "", cursor = 0), continueAt("- "))
        assertEquals(ListContinuation.Edit(0, 7, "", cursor = 0), continueAt("- [ ] "))
        assertEquals(ListContinuation.Edit(0, 4, "", cursor = 0), continueAt("1. "))
    }

    @Test
    fun `plain lines keep default behaviour`() {
        assertNull(continueAt("普通行"))
        assertNull(continueAt(""))
        assertNull(continueAt("# 标题"))
    }

    @Test
    fun `continuation works in the middle of a multi line document`() {
        // 第一行是普通段落，第二行是列表项：只在列表行续行，不误改上一行。
        val text = "开头\n- 一\n"
        val newline = text.lastIndexOf('\n')
        val edit = ListContinuation.onNewline(text, newline)
        assertEquals(ListContinuation.Edit(newline + 1, newline + 1, "- ", newline + 3), edit)
    }
}
