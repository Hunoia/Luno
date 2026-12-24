package hunoia.luno.notes.markdown

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Test

/** 整行前缀切换：标题 / 列表 / 任务互斥，引用正交，缩进与多行选区保留。 */
class BlockFormatTest {

    private fun edit(text: String, selection: TextRange, style: BlockStyle): Pair<String, TextRange> {
        val result = BlockFormat.toggle(text, selection, style)
        val applied = text.replaceRange(result.start, result.end, result.replacement)
        return applied to result.selection
    }

    @Test
    fun `heading toggles on and off and keeps the caret in the body`() {
        assertEquals("## hello" to TextRange(5), edit("hello", TextRange(2), BlockStyle.Heading))
        assertEquals("hello" to TextRange(2), edit("## hello", TextRange(5), BlockStyle.Heading))
    }

    @Test
    fun `any heading level is removed when all lines are headings`() {
        // 单行：已有标题 → 取消，不留 `## `。
        assertEquals("a" to TextRange(0), edit("# a", TextRange(1), BlockStyle.Heading))
        assertEquals("a\nb" to TextRange(0, 3), edit("# a\n### b", TextRange(0, 9), BlockStyle.Heading))
    }

    @Test
    fun `bullet and task replace each other and toggle off`() {
        assertEquals("- item" to TextRange(4), edit("item", TextRange(2), BlockStyle.Bullet))
        assertEquals("- [ ] item" to TextRange(6), edit("- item", TextRange(2), BlockStyle.Task))
        assertEquals("- item" to TextRange(2), edit("- [ ] item", TextRange(6), BlockStyle.Bullet))
        assertEquals("item" to TextRange(0), edit("- item", TextRange(2), BlockStyle.Bullet))
        assertEquals("item" to TextRange(0), edit("- [ ] item", TextRange(6), BlockStyle.Task))
    }

    @Test
    fun `ordered list is treated as a bullet for toggling`() {
        assertEquals("item" to TextRange(0), edit("1. item", TextRange(3), BlockStyle.Bullet))
    }

    @Test
    fun `quote is orthogonal to headings and lists`() {
        assertEquals("> - item" to TextRange(0), edit("- item", TextRange(0), BlockStyle.Quote))
        assertEquals("- item" to TextRange(0), edit("> - item", TextRange(0), BlockStyle.Quote))
        assertEquals("> ## title" to TextRange(0), edit("## title", TextRange(0), BlockStyle.Quote))
    }

    @Test
    fun `indentation is preserved`() {
        assertEquals("  item" to TextRange(2), edit("  - item", TextRange(4), BlockStyle.Bullet))
        assertEquals("  - [ ] item" to TextRange(10), edit("  item", TextRange(4), BlockStyle.Task))
    }

    @Test
    fun `multiline selection applies to every covered line`() {
        assertEquals("## a\n## b" to TextRange(3, 9), edit("a\nb", TextRange(0, 3), BlockStyle.Heading))
        assertEquals("a\nb" to TextRange(0, 3), edit("## a\n## b", TextRange(0, 9), BlockStyle.Heading))
    }

    @Test
    fun `empty line gets a prefix and an empty document can be formatted`() {
        assertEquals("## " to TextRange(3), edit("", TextRange(0), BlockStyle.Heading))
        assertEquals("- [ ] " to TextRange(6), edit("", TextRange(0), BlockStyle.Task))
    }

    @Test
    fun `caret at end of text with trailing newline formats empty last line without crashing`() {
        val result = BlockFormat.toggle("abc\n", TextRange(4), BlockStyle.Heading)
        val applied = "abc\n".replaceRange(result.start, result.end, result.replacement)
        assertEquals("abc\n## ", applied)
    }

    @Test
    fun `caret inside the removed prefix clamps to the line start`() {
        assertEquals("hello" to TextRange(0), edit("## hello", TextRange(1), BlockStyle.Heading))
    }
}
