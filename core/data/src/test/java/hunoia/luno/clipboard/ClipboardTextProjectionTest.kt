package hunoia.luno.clipboard

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剪贴板查询投影（`:core:data` internal）：搜索面板与空态只消费这里的结果，
 * 不再各自从裸历史里拼第二套口径。
 */
class ClipboardTextProjectionTest {
    private fun text(
        value: String,
        pinned: Boolean = false,
    ) = ClipboardEntry(kind = ClipKind.TEXT, text = value, pinned = pinned)

    private fun image(name: String) = ClipboardEntry(kind = ClipKind.IMAGE, imagePath = name, mime = "image/png")

    @Test
    fun `search pool includes pinned and history text alike`() {
        val out =
            ClipboardHistory()
                .record(text("visible", pinned = true), now = 1L)
                .record(text("code", pinned = true), now = 2L)
                .record(text("plain"), now = 3L)
                .record(image("shot.png"), now = 4L)

        val pool = out.searchPool()
        assertEquals(listOf("code", "visible"), pool.pinned)
        assertEquals(listOf("plain"), pool.history)
    }

    @Test
    fun `recent text entries order by time and include pinned`() {
        val out =
            ClipboardHistory()
                .record(text("old"), now = 1L)
                .record(image("shot.png"), now = 2L)
                .record(text("fixed", pinned = true), now = 3L)
                .record(text("new"), now = 4L)

        // 固定/非固定一视同仁，只按时间倒序；图片与空白文本不参与。
        assertEquals(listOf("new", "fixed", "old"), out.recentTextEntries(3).map { it.text })
        assertEquals(listOf("new"), out.recentTextEntries(1).map { it.text })
        assertTrue(out.recentTextEntries(0).isEmpty())
    }

    @Test
    fun `recent text entries keep storage order for legacy zero timestamps`() {
        // 老备份条目 time 可能为 0；同等时间下保持存储顺序（稳定排序），不能乱序。
        val legacy =
            ClipboardHistory(
                entries =
                    listOf(
                        ClipboardEntry(kind = ClipKind.TEXT, text = "a", time = 0L),
                        ClipboardEntry(kind = ClipKind.TEXT, text = "b", time = 0L),
                    ),
            )
        assertEquals(listOf("a", "b"), legacy.recentTextEntries(2).map { it.text })
    }
}