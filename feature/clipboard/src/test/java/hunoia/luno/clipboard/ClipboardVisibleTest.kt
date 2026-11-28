package hunoia.luno.clipboard

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 剪贴板页可见口径：隐藏图片 → 查询匹配 → 固定置顶。 */
class ClipboardVisibleTest {

    private fun text(value: String, pinned: Boolean = false, time: Long = 1L) = ClipboardEntry(kind = ClipKind.TEXT, text = value, pinned = pinned, time = time)

    private fun image(name: String, pinned: Boolean = false, mime: String? = "image/png", time: Long = 1L) = ClipboardEntry(kind = ClipKind.IMAGE, imagePath = name, mime = mime, pinned = pinned, time = time)

    @Test
    fun `pinned entries come first and keep their relative order`() {
        val entries = listOf(text("new"), text("pinned", pinned = true), text("older"), text("p2", pinned = true))

        val visible = clipboardVisibleEntries(entries, query = "", hideImages = false)

        assertEquals(listOf("pinned", "p2", "new", "older"), visible.map { it.text })
    }

    @Test
    fun `hide images drops both pinned and ordinary image entries`() {
        val entries = listOf(text("a"), image("pin.png", pinned = true), image("b.png"), text("c"))

        val visible = clipboardVisibleEntries(entries, query = "", hideImages = true)

        assertEquals(listOf("a", "c"), visible.map { it.text })
        assertTrue(visible.none { it.kind == ClipKind.IMAGE })
    }

    @Test
    fun `hide images also applies to search results`() {
        val entries = listOf(text("hello"), image("hello.png", mime = "image/hello"))

        val visible = clipboardVisibleEntries(entries, query = "hello", hideImages = true)

        assertEquals(listOf("hello"), visible.map { it.text })
    }

    @Test
    fun `query matches text and image mime across kinds`() {
        val entries = listOf(text("Code 123"), image("shot", mime = "image/webp"), text("plain"))

        val byText = clipboardVisibleEntries(entries, query = "code", hideImages = false)
        val byMime = clipboardVisibleEntries(entries, query = "webp", hideImages = false)

        assertEquals(listOf("Code 123"), byText.map { it.text })
        assertEquals(listOf(ClipKind.IMAGE), byMime.map { it.kind })
    }

    @Test
    fun `blank query returns everything not hidden`() {
        val entries = listOf(text("a"), image("b.png"), text("c"))

        assertEquals(3, clipboardVisibleEntries(entries, query = "   ", hideImages = false).size)
    }
}
