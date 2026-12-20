package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.NotificationChannelImportance
import hunoia.luno.config.model.notification.NotificationKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 通道注册表：类型 → 通道定义的完整性（新增类型时这里会失败提醒）。 */
class NotificationChannelRegistryTest {

    @Test
    fun `每个类型都有注册项`() {
        for (kind in NotificationKind.entries) {
            val entry = NotificationChannelRegistry.entry(kind)
            assertTrue(entry.baseId.isNotBlank())
        }
    }

    @Test
    fun `通道 id 互不冲突`() {
        val ids = NotificationKind.entries.map { NotificationChannelRegistry.id(it) }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `合并类型各自一条通道`() {
        assertEquals("records_reminder", NotificationChannelRegistry.id(NotificationKind.REMINDER))
        assertEquals("system_event", NotificationChannelRegistry.id(NotificationKind.SYSTEM))
        // 旧的 habit / todo / trend / backup / incident 通道不再由注册表创建。
        assertEquals(4, NotificationKind.entries.size)
    }

    @Test
    fun `提醒类高重要级且提示静音`() {
        assertEquals(NotificationChannelImportance.HIGH, NotificationChannelRegistry.entry(NotificationKind.REMINDER).importance)
        assertEquals(NotificationChannelImportance.DEFAULT, NotificationChannelRegistry.entry(NotificationKind.SYSTEM).importance)
        assertFalse(NotificationChannelRegistry.entry(NotificationKind.PROMPT).sound)
        assertFalse(NotificationChannelRegistry.entry(NotificationKind.PROMPT).vibration)
        assertTrue(NotificationChannelRegistry.entry(NotificationKind.SYSTEM).showBadge)
    }

    @Test
    fun `动作提示走固定通道`() {
        assertEquals(
            NotificationChannelRegistry.PROMPT_CHANNEL_ID,
            NotificationChannelRegistry.id(NotificationKind.PROMPT),
        )
    }
}
