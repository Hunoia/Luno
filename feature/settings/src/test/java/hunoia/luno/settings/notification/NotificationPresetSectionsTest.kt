package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预设编辑页分组注册表与使用数推导：Toast / 实时 / 岛的可见性边界。 */
class NotificationPresetSectionsTest {

    private fun visibleIds(style: NotificationStyle, kinds: List<NotificationKind> = emptyList()) = NotificationPresetSections.visible(style, kinds).map { it.id }

    @Test
    fun `Toast 只保留名称与模式`() {
        val ids = visibleIds(NotificationStyle(mode = NotificationMode.TOAST))
        assertTrue(NotificationPresetSectionId.Name in ids)
        assertTrue(NotificationPresetSectionId.Mode in ids)
        assertFalse(NotificationPresetSectionId.Icon in ids)
        assertFalse(NotificationPresetSectionId.Behavior in ids)
        assertFalse(NotificationPresetSectionId.Aggregation in ids)
    }

    @Test
    fun `标准通知不显示实时与岛分组`() {
        val ids = visibleIds(NotificationStyle(mode = NotificationMode.STANDARD))
        assertTrue(NotificationPresetSectionId.Behavior in ids)
        assertFalse(NotificationPresetSectionId.Live in ids)
        assertFalse(NotificationPresetSectionId.IslandBasic in ids)
    }

    @Test
    fun `实时显示实时分组且不显示岛分组`() {
        val ids = visibleIds(NotificationStyle(mode = NotificationMode.LIVE))
        assertTrue(NotificationPresetSectionId.Live in ids)
        assertFalse(NotificationPresetSectionId.IslandBasic in ids)
    }

    @Test
    fun `超级岛同时显示实时回退与岛分组`() {
        val ids = visibleIds(NotificationStyle(mode = NotificationMode.ISLAND))
        assertTrue(NotificationPresetSectionId.Live in ids)
        assertTrue(NotificationPresetSectionId.IslandBasic in ids)
        assertTrue(NotificationPresetSectionId.IslandColor in ids)
        assertTrue(NotificationPresetSectionId.IslandExperiments in ids)
    }

    @Test
    fun `PROMPT 隐式回退提示预设计入使用数`() {
        val display = NotificationDisplaySettings()
        assertEquals(1, usageCount(display, NotificationDisplaySettings.PROMPT_PRESET_ID))
        assertEquals(1, usageCount(display, NotificationDisplaySettings.DEFAULT_PRESET_ID))
        assertEquals(0, usageCount(display, "unused"))
    }
}
