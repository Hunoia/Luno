package hunoia.luno.records.note.markdown

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 实时预览的纯变换契约：只断言「显示文本 + 样式区间」，不依赖 Compose 布局。
 *
 * 光标放在文末空行时，前面所有行都是非当前行（标记隐藏）；光标进入某行时该行保留源码标记。
 */
class MarkdownPreviewPlanTest {

    private fun apply(source: String, plan: MarkdownPreviewPlan): String {
        val builder = StringBuilder(source)
        plan.replacements
            .sortedByDescending { it.range.start }
            .forEach { builder.replace(it.range.start, it.range.end, it.text) }
        return builder.toString()
    }

    private fun styleTexts(display: String, plan: MarkdownPreviewPlan, kind: MarkdownSpanKind): List<String> = plan.styles
        .filter { it.kind == kind }
        .map { display.substring(plan.displayOffset(it.range.start), plan.displayOffset(it.range.end)) }

    private fun planOf(source: String, cursor: Int = source.length, hideMarkers: Boolean = true) = MarkdownPreviewPlanner.plan(source, TextRange(cursor, cursor), hideMarkers)

    @Test
    fun `inactive lines hide heading emphasis and code markers`() {
        val source = "# Title\n\n**bold** and `code`\n\n"
        val plan = planOf(source)
        val display = apply(source, plan)

        assertEquals("Title\n\nbold and code\n\n", display)
        assertEquals(listOf("Title"), styleTexts(display, plan, MarkdownSpanKind.Heading1))
        assertEquals(listOf("bold"), styleTexts(display, plan, MarkdownSpanKind.Bold))
        assertEquals(listOf("code"), styleTexts(display, plan, MarkdownSpanKind.InlineCode))
    }

    @Test
    fun `active line keeps syntax markers and dims them`() {
        val source = "# Title\n\nbody\n"
        val plan = planOf(source, cursor = 2)
        val display = apply(source, plan)

        assertEquals(source, display)
        assertEquals(listOf("# "), styleTexts(display, plan, MarkdownSpanKind.Marker))
        assertEquals(listOf("Title"), styleTexts(display, plan, MarkdownSpanKind.Heading1))
    }

    @Test
    fun `source mode never hides markers`() {
        val source = "# Title\n\n**bold**\n"
        val plan = planOf(source, hideMarkers = false)

        assertEquals(source, apply(source, plan))
        assertTrue(styleTexts(source, plan, MarkdownSpanKind.Marker).contains("# "))
        assertTrue(styleTexts(source, plan, MarkdownSpanKind.Marker).contains("**"))
        assertEquals(listOf("bold"), styleTexts(source, plan, MarkdownSpanKind.Bold))
    }

    @Test
    fun `bullet and task markers become glyphs outside the active line`() {
        val source = "- one\n- [x] done\n\n"
        val plan = planOf(source)
        val display = apply(source, plan)

        assertEquals("• one\n☑ done\n\n", display)
    }

    @Test
    fun `active task line keeps its source marker`() {
        val source = "- one\n- [x] done\n\n"
        val plan = planOf(source, cursor = 0)
        val display = apply(source, plan)

        assertEquals("- one\n☑ done\n\n", display)
    }

    @Test
    fun `list item starting with a code block still gets a marker`() {
        val source = "- \u0060\u0060\u0060\n  code\n  \u0060\u0060\u0060\n\n"
        assertEquals("• \u0060\u0060\u0060\n  code\n  \u0060\u0060\u0060\n\n", apply(source, planOf(source)))
    }

    @Test
    fun `blockquote prefixes become a bar`() {
        val source = "> quote\n\n"
        val plan = planOf(source)
        assertEquals("▎ quote\n\n", apply(source, plan))
    }

    @Test
    fun `quote prefix keeps surrounding indentation`() {
        val source = "  > quote\n\n"
        val plan = planOf(source)
        assertEquals("  ▎ quote\n\n", apply(source, plan))
    }

    @Test
    fun `autolinks keep only the url`() {
        val source = "see <https://example.com>\n\n"
        val plan = planOf(source)
        val display = apply(source, plan)

        assertEquals("see https://example.com\n\n", display)
        assertEquals(listOf("https://example.com"), styleTexts(display, plan, MarkdownSpanKind.Link))
    }

    @Test
    fun `links keep only their label`() {
        val source = "[link](https://example.com)\n\n"
        val plan = planOf(source)
        val display = apply(source, plan)

        assertEquals("link\n\n", display)
        assertEquals(listOf("link"), styleTexts(display, plan, MarkdownSpanKind.Link))
    }

    @Test
    fun `nested emphasis composes both styles`() {
        val source = "***x***\n\n"
        val plan = planOf(source)
        val display = apply(source, plan)

        assertEquals("x\n\n", display)
        assertEquals(listOf("x"), styleTexts(display, plan, MarkdownSpanKind.Bold))
        assertEquals(listOf("x"), styleTexts(display, plan, MarkdownSpanKind.Italic))
    }

    @Test
    fun `fenced code keeps fences and styles only the content`() {
        val source = "```kt\nval x = 1\n```\n\n"
        val plan = planOf(source)
        val display = apply(source, plan)

        assertEquals(source, display)
        assertEquals(listOf("val x = 1"), styleTexts(display, plan, MarkdownSpanKind.CodeBlock))
    }

    @Test
    fun `long documents fall back to no transformation`() {
        val source = "# " + "字".repeat(MarkdownPreviewPlanner.MaxTransformLength)
        val plan = planOf(source)
        assertTrue(plan.replacements.isEmpty())
        assertTrue(plan.styles.isEmpty())
    }
}
