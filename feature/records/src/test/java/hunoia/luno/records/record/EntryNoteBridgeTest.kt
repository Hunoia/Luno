package hunoia.luno.records.record

import hunoia.luno.config.model.records.EntryMaxTextLength
import hunoia.luno.config.model.records.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryNoteBridgeTest {

    private fun note(title: String = "", body: String = "") = Note(
        id = "n",
        title = title,
        body = body,
        createdAtMillis = 0L,
        updatedAtMillis = 0L,
    )

    @Test
    fun `empty title and body is rejected`() {
        assertNull(noteToEntryImport(note("   ", "  ")))
    }

    @Test
    fun `title only and body only are used directly`() {
        assertEquals(NoteToEntryImport("标题", false), noteToEntryImport(note(title = " 标题 ")))
        assertEquals(NoteToEntryImport("正文", false), noteToEntryImport(note(body = " 正文 ")))
    }

    @Test
    fun `title and body combine with a blank line`() {
        assertEquals(
            NoteToEntryImport("标题\n\n正文", false),
            noteToEntryImport(note(title = "标题", body = "正文")),
        )
    }

    @Test
    fun `over limit text is truncated and flagged`() {
        val result = noteToEntryImport(note(body = "a".repeat(EntryMaxTextLength + 5)))
        assertTrue(result?.truncated == true)
        assertEquals(EntryMaxTextLength, result?.text?.length)
        assertFalse(noteToEntryImport(note(body = "a".repeat(EntryMaxTextLength)))?.truncated == true)
    }
}
