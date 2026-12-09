package hunoia.luno.runtime.floatball

import android.app.ActivityOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 通知点击启动参数的回归门禁：目标页必须全屏，不被 PI 自带的 freeform 窗口模式带走。
 *
 * 窗口模式键与档位都是 `ActivityOptions` 的公开常量，这里只断言映射，不触达 Android 运行时。
 */
class NotificationOpenLaunchTest {

    @Test
    fun `window mode key stays the AOSP freeform override key`() {
        assertEquals("android.activity.windowingMode", NotificationOpenLaunch.KEY_WINDOWING_MODE)
        assertEquals(1, NotificationOpenLaunch.WINDOWING_MODE_FULLSCREEN)
    }

    @Test
    fun `bal mode follows sdk hardening`() {
        assertNull(NotificationOpenLaunch.pendingIntentBalMode(33))
        assertEquals(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            NotificationOpenLaunch.pendingIntentBalMode(34) ?: -1,
        )
        assertEquals(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            NotificationOpenLaunch.pendingIntentBalMode(35) ?: -1,
        )
        assertEquals(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE,
            NotificationOpenLaunch.pendingIntentBalMode(36) ?: -1,
        )
    }
}
