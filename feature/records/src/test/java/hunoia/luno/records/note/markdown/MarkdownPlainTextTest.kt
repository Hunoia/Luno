package hunoia.luno.records.note.markdown

import hunoia.luno.config.model.records.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 列表 / 归档的 Markdown 纯文本口径：去掉语法标记，但保留可读行与换行。 */
class MarkdownPlainTextTest {

    private fun note(title: String = "", body: String = "") = Note(
        id = "n1",
        title = title,
        body = body,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
    )

    @Test
    fun `plain text strips block and inline syntax`() {
        val source = """
            # 标题

            **粗体** 与 *斜体*，`代码`，~~删除线~~

            - 一
            - 二

            > 引用

            ```kt
            val x = 1
            ```

            [链接](https://example.com)
        """.trimIndent()
        assertEquals(
            "标题\n\n粗体 与 斜体，代码，删除线\n\n一\n二\n\n引用\n\nval x = 1\n\n链接",
            markdownPlainText(source),
        )
    }

    @Test
    fun `task markers are not text`() {
        assertEquals(
            "未完成\n完成",
            markdownPlainText("- [ ] 未完成\n- [x] 完成"),
        )
    }

    @Test
    fun `tables keep one readable line per row`() {
        assertEquals(
            "a | b\n1 | 2",
            markdownPlainText("| a | b |\n| --- | --- |\n| 1 | 2 |"),
        )
    }

    @Test
    fun `listTitle falls back to the first plain body line`() {
        assertEquals("标题", note(body = "# 标题\n\n正文").listTitle())
        assertEquals("正文", note(body = "\n\n正文\n第二行").listTitle())
        assertEquals("", note().listTitle())
    }

    @Test
    fun `explicit title is not parsed as markdown`() {
        assertEquals("# 标题", note(title = "# 标题", body = "正文").listTitle())
    }

    @Test
    fun `listPreview skips the line used as fallback title`() {
        assertEquals("正文", note(body = "# 标题\n\n正文").listPreview())
        assertEquals(
            "标题\n\n正文",
            note(title = "显式标题", body = "# 标题\n\n正文").listPreview(),
        )
        assertEquals("", note(body = "只有一行").listPreview())
    }

    @Test
    fun `listSummary is one capped line after the fallback title`() {
        assertEquals("第二行", note(body = "第一行\n第二行").listSummary())
        assertEquals("正文行", note(title = "标题", body = "正文行").listSummary())
        assertEquals(80, note(title = "标题", body = "字".repeat(200)).listSummary().length)
    }

    @Test
    fun `listPreview is capped at code points`() {
        val longBody = "字".repeat(400)
        assertEquals(240, note(title = "标题", body = longBody).listPreview().length)
    }

    @Test
    fun `plain text never leaks markdown markers`() {
        val plain = markdownPlainText("**粗体** `代码` [链接](https://x.y) ~~删除~~")
        assertTrue(plain.none { it in "*`[]~" })
        assertEquals("粗体 代码 链接 删除", plain)
    }
}
