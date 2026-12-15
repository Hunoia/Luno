package hunoia.luno.config.model.records

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 笔记只读端口契约：缺省失败、安装替换、快照展示口径。 */
class NotesReadPortTest {

    private fun note(
        id: String,
        title: String = "",
        body: String = "",
        updatedAt: Long = 1_000L,
        pinned: Boolean = false,
    ) = Note(
        id = id,
        title = title,
        body = body,
        createdAtMillis = 500L,
        updatedAtMillis = updatedAt,
        pinned = pinned,
    )

    @Test
    fun `missing port fails with a reason instead of throwing`() = runBlocking {
        NotesReadPorts.install(null)
        val result = NotesReadPorts.current.recent(10)
        assertTrue(result is NotesReadResult.Failure)
        assertTrue((result as NotesReadResult.Failure).reason.isNotBlank())
    }

    @Test
    fun `installed port is used and can be reset`() = runBlocking {
        NotesReadPorts.install(
            object : NotesReadPort {
                override suspend fun recent(limit: Int): NotesReadResult = NotesReadResult.Success(
                    listOf(NoteSearchHit(id = "n1", title = "标题", snippet = "正文", updatedAtMillis = 1)),
                )
            },
        )
        assertEquals(1, (NotesReadPorts.current.recent(10) as NotesReadResult.Success).notes.size)
        NotesReadPorts.install(null)
    }

    @Test
    fun `display title falls back to the first body line without markers`() {
        assertEquals("购物", note(id = "n", title = "购物", body = "正文").searchDisplayTitle())
        assertEquals("正文首行", note(id = "n", body = "\n\n# 正文首行\n第二行").searchDisplayTitle())
        assertEquals("", note(id = "n").searchDisplayTitle())
    }

    @Test
    fun `excerpt strips line markers and collapses whitespace`() {
        val excerpt = note(
            id = "n",
            body = "# 标题\n\n- [ ] 待办\n> 引用\n```kt\nval x = 1\n```\n正文",
        ).searchExcerpt()
        assertEquals("标题 待办 引用 正文", excerpt)
    }

    @Test
    fun `excerpt is capped at 240 code points`() {
        val excerpt = note(id = "n", body = "字".repeat(400)).searchExcerpt()
        assertEquals(240, excerpt.codePointCount(0, excerpt.length))
    }
}
