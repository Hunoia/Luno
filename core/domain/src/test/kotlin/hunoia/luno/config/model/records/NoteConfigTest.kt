package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 笔记域纯函数契约：归一化上限、分区排序、归档与容量闸。
 *
 * 存储是 Room，但这些判定全部在 `:core:domain`，可在纯 JVM 验证。
 */
class NoteConfigTest {

    private fun note(
        id: String,
        title: String = "",
        body: String = "",
        updatedAt: Long = 1_000L,
        archived: Boolean = false,
    ) = Note(
        id = id,
        title = title,
        body = body,
        createdAtMillis = 500L,
        updatedAtMillis = updatedAt,
        archived = archived,
    )

    // ---------- 归一化 ----------

    @Test
    fun `normalize trims title and body`() {
        val normalized = note(id = "n1", title = "  标题  ", body = "\n正文\n").normalized()
        assertEquals("标题", normalized.title)
        assertEquals("正文", normalized.body)
    }

    @Test
    fun `normalize turns whitespace-only content into empty`() {
        // 保存门面的拒写前提：纯空白内容归一化后必须整体为空（含标题与正文首行）。
        val normalized = note(id = "n1", title = "  \t ", body = "\n\n  \t\n").normalized()
        assertEquals("", normalized.title)
        assertEquals("", normalized.body)
        assertEquals("", normalized.displayTitle())
        assertEquals("", normalized.summaryText())
    }

    @Test
    fun `normalize caps title and body at code points`() {
        val normalized = note(
            id = "n1",
            title = "字".repeat(NoteMaxTitleLength + 10),
            body = "文".repeat(NoteMaxBodyLength + 10),
        ).normalized()
        assertEquals(NoteMaxTitleLength, normalized.title.codePointCount(0, normalized.title.length))
        assertEquals(NoteMaxBodyLength, normalized.body.codePointCount(0, normalized.body.length))
    }

    @Test
    fun `normalize never splits surrogate pairs`() {
        // 每个 emoji 是两个 UTF-16 单元；按 code point 截断时必须整颗保留。
        val emoji = "\uD83D\uDE00" // 😀
        val normalized = note(id = "n1", title = emoji.repeat(NoteMaxTitleLength + 5)).normalized()
        assertEquals(NoteMaxTitleLength, normalized.title.codePointCount(0, normalized.title.length))
        // 截断结果是完整的 emoji 串：UTF-16 长度 = 2 × 200，且不含孤立代理。
        assertEquals(NoteMaxTitleLength * 2, normalized.title.length)
        assertEquals(emoji.repeat(NoteMaxTitleLength), normalized.title)
    }

    // ---------- 列表分区与排序 ----------

    @Test
    fun `active keeps non-archived sorted by updated desc`() {
        val config = NoteConfig(
            notes = listOf(
                note(id = "a", updatedAt = 10),
                note(id = "b", updatedAt = 30),
                note(id = "c", updatedAt = 20, archived = true),
            ),
        )
        assertEquals(listOf("b", "a"), config.active.map { it.id })
        assertEquals(listOf("c"), config.archivedNotes.map { it.id })
    }

    // ---------- 写入 ----------

    @Test
    fun `withNote appends new note`() {
        val config = NoteConfig()
        val next = config.withNote(note(id = "n1"))
        assertNotNull(next)
        assertEquals(listOf("n1"), next!!.notes.map { it.id })
    }

    @Test
    fun `withNote replaces existing in place`() {
        val config = NoteConfig(notes = listOf(note(id = "n1", title = "旧")))
        val next = config.withNote(note(id = "n1", title = "新"))
        assertEquals(1, next!!.notes.size)
        assertEquals("新", next.notes.first().title)
    }

    @Test
    fun `withNote rejects when count cap reached`() {
        val notes = (1..NoteMaxCount).map { note(id = "n$it") }
        val config = NoteConfig(notes = notes)
        assertNull(config.withNote(note(id = "overflow")))
        // 替换已有条目不受容量闸限制。
        assertNotNull(config.withNote(note(id = "n1", title = "改")))
    }

    @Test
    fun `withArchived toggles flag and is idempotent for unknown id`() {
        val config = NoteConfig(notes = listOf(note(id = "n1")))
        val archived = config.withArchived("n1", archived = true)
        assertEquals(true, archived.notes.first().archived)
        assertEquals(false, archived.withArchived("n1", archived = false).notes.first().archived)
        assertSame(config, config.withArchived("missing", archived = true))
    }

    // ---------- 展示 ----------

    @Test
    fun `displayTitle falls back to first non-empty body line`() {
        assertEquals("标题", note(id = "n1", title = "标题", body = "正文").displayTitle())
        assertEquals("正文首行", note(id = "n1", body = "\n  \n正文首行\n第二行").displayTitle())
        assertEquals("", note(id = "n1").displayTitle())
    }

    @Test
    fun `summaryText skips the line already used as title`() {
        assertEquals("第二行", note(id = "n1", body = "第一行\n第二行").summaryText())
        assertEquals("正文行", note(id = "n1", title = "标题", body = "正文行").summaryText())
        assertEquals("", note(id = "n1", title = "标题").summaryText())
    }

    @Test
    fun `summaryText is capped to one readable line`() {
        val longLine = "字".repeat(200)
        assertEquals(80, note(id = "n1", title = "标题", body = longLine).summaryText().length)
    }

    @Test
    fun `previewText keeps body when title is set`() {
        assertEquals("第一行\n第二行", note(id = "n1", title = "标题", body = "第一行\n第二行").previewText())
    }

    @Test
    fun `previewText skips the first non-empty line used as title`() {
        assertEquals(
            "第二行\n\n第四行",
            note(id = "n1", body = "\n  第一行\n第二行\n\n第四行").previewText(),
        )
        assertEquals("", note(id = "n1", body = "只有一行").previewText())
        assertEquals("", note(id = "n1").previewText())
    }

    @Test
    fun `previewText is capped at code points`() {
        val longBody = "字".repeat(400)
        assertEquals(240, note(id = "n1", title = "标题", body = longBody).previewText().length)
    }
}
