package hunoia.luno.records

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 记录中心方形卡列数判据（ui-guidelines §4.1.1）。
 *
 * 常规字号两列；`fontScale` 到 [RecordGridMinFontScale] 后单列，避免 160dp 卡里
 * 标题 / 提醒 / 点阵被挤到换行或裁切。
 */
class RecordGridTest {
    @Test
    fun `regular font keeps two columns`() {
        assertEquals(2, recordGridColumns(fontScale = 1.0f))
        assertEquals(2, recordGridColumns(fontScale = 1.29f))
        assertEquals(2, recordGridColumns(fontScale = 1.4f))
        assertEquals(2, recordGridColumns(fontScale = 1.49f))
    }

    @Test
    fun `large font falls back to one column`() {
        assertEquals(1, recordGridColumns(fontScale = RecordGridMinFontScale))
        assertEquals(1, recordGridColumns(fontScale = 1.6f))
        assertEquals(1, recordGridColumns(fontScale = 2.0f))
    }

    @Test
    fun `threshold matches the shared grid step`() {
        assertEquals(1.5f, RecordGridMinFontScale)
    }
}
