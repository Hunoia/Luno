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
        pinned: Boolean = false,
    ) = Note(
        id = id,
        title = title,
        body = body,
        createdAtMillis = 500L,
        updatedAtMillis = updatedAt,
        archived = archived,
        pinned = pinned,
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

    @Test
    fun `active puts pinned first then updated desc`() {
        val config = NoteConfig(
            notes = listOf(
                note(id = "a", updatedAt = 30),
                note(id = "b", updatedAt = 10, pinned = true),
                note(id = "c", updatedAt = 20, pinned = true),
                note(id = "d", updatedAt = 40, archived = true, pinned = true),
            ),
        )
        // 归档项即使置顶也不进默认列表。
        assertEquals(listOf("c", "b", "a"), config.active.map { it.id })
    }

    // ---------- 搜索 ----------

    @Test
    fun `searchNotes matches title or body ignoring case`() {
        val config = NoteConfig(
            notes = listOf(
                note(id = "a", title = "Shopping List"),
                note(id = "b", body = "买牛奶 SHOPPING"),
                note(id = "c", body = "无关内容"),
                note(id = "d", title = "shopping", archived = true),
            ),
        )
        assertEquals(listOf("a", "b"), config.searchNotes("shopping").map { it.id })
        // 空格查询 = 空结果（不返回全量）；归档项不参与。
        assertEquals(emptyList<Note>(), config.searchNotes("   "))
    }

    @Test
    fun `searchNotes keeps active ordering`() {
        val config = NoteConfig(
            notes = listOf(
                note(id = "old", body = "todo", updatedAt = 1),
                note(id = "pin", body = "todo", updatedAt = 2, pinned = true),
                note(id = "new", body = "todo", updatedAt = 3),
            ),
        )
        assertEquals(listOf("pin", "new", "old"), config.searchNotes("todo").map { it.id })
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

    @Test
    fun `withPinned toggles flag and is idempotent for unknown id`() {
        val config = NoteConfig(notes = listOf(note(id = "n1")))
        val pinned = config.withPinned("n1", pinned = true)
        assertEquals(true, pinned.notes.first().pinned)
        assertEquals(false, pinned.withPinned("n1", pinned = false).notes.first().pinned)
        assertSame(config, config.withPinned("missing", pinned = true))
    }

    @Test
    fun `withoutNote removes the note`() {
        val config = NoteConfig(notes = listOf(note(id = "a"), note(id = "b", archived = true)))
        val next = config.withoutNote("b")
        assertEquals(listOf("a"), next.notes.map { it.id })
    }

    @Test
    fun `withoutNote is idempotent for unknown id`() {
        val config = NoteConfig(notes = listOf(note(id = "a")))
        assertSame(config, config.withoutNote("missing"))
    }
}
