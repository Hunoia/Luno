package hunoia.luno.clipboard

import hunoia.luno.bridge.system.ClipboardContent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 采集入库判据的纯函数单测：自写内容 / 空内容不入库。
 *
 * 守护「复制一张图，列表多出一张同样的图」的跨进程回归：监听宿主（`:service`）读到的
 * 自写内容必须被判为不入库，否则会把 `:app` 刚复制进剪贴板的图再存一份。
 */
class CaptureDecisionTest {
    private val text = ClipboardContent.Text("hello")

    @Test
    fun `普通外部内容入库`() {
        assertTrue(shouldRecordCaptured(text, selfWritten = false))
    }

    @Test
    fun `空内容不入库`() {
        assertFalse(shouldRecordCaptured(null, selfWritten = false))
    }

    @Test
    fun `Luno 自写内容不入库`() {
        assertFalse(shouldRecordCaptured(text, selfWritten = true))
    }
}
