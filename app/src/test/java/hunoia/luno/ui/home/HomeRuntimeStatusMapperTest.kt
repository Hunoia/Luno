package hunoia.luno.ui.home

import hunoia.luno.shizuku.ShizukuStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 运行状态卡的档位映射：颜色 / 形状 / 主行动都依赖这套映射，单独测纯函数。
 */
class HomeRuntimeStatusMapperTest {
    private val shizukuReady = ShizukuStatus(binderAlive = true, permissionGranted = true)

    @Test
    fun `all good maps to running`() {
        val status = map(accessibility = true, gesture = true, keepAlive = true)
        assertEquals(HomeRuntimeStatusLevel.Running, status.level)
        assertEquals(HomePrimaryIssue.None, status.primaryIssue)
        assertEquals(4, status.items.size)
        assertEquals(HomeShizukuUiStatus.Authorized, status.shizuku)
    }

    @Test
    fun `accessibility disabled is unavailable`() {
        val status = map(accessibility = false, gesture = true, keepAlive = true)
        assertEquals(HomeRuntimeStatusLevel.Unavailable, status.level)
        assertEquals(HomePrimaryIssue.AccessibilityDisabled, status.primaryIssue)
    }

    @Test
    fun `gesture disabled is unavailable when accessibility is on`() {
        val status = map(accessibility = true, gesture = false, keepAlive = true)
        assertEquals(HomeRuntimeStatusLevel.Unavailable, status.level)
        assertEquals(HomePrimaryIssue.GestureDisabled, status.primaryIssue)
    }

    @Test
    fun `keep-alive disabled is needs attention`() {
        val status = map(accessibility = true, gesture = true, keepAlive = false)
        assertEquals(HomeRuntimeStatusLevel.NeedsAttention, status.level)
        assertEquals(HomePrimaryIssue.KeepAliveDisabled, status.primaryIssue)
    }

    @Test
    fun `shizuku status maps to ui status`() {
        with(HomeRuntimeStatusMapper) {
            assertEquals(HomeShizukuUiStatus.Authorized, ShizukuStatus(true, true).toUiStatus())
            assertEquals(HomeShizukuUiStatus.NotAuthorized, ShizukuStatus(true, false).toUiStatus())
            assertEquals(HomeShizukuUiStatus.NotRunning, ShizukuStatus(false, false).toUiStatus())
        }
    }

    private fun map(
        accessibility: Boolean,
        gesture: Boolean,
        keepAlive: Boolean,
    ): HomeRuntimeStatus = HomeRuntimeStatusMapper.map(
        isAccessibilityEnabled = accessibility,
        isGestureSwitchEnabled = gesture,
        isKeepAliveEnabled = keepAlive,
        shizukuStatus = shizukuReady,
    )
}
