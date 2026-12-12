package hunoia.luno.action.controller

import android.view.accessibility.AccessibilityWindowInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 输入定位窗口门禁：只认应用窗口 `TYPE_APPLICATION`。
 *
 * 回归背景：曾按「窗口包名 == 自己」把自家窗口整类跳过，Luno 自己的 Activity 也被一起
 * 排除，表现为「剪贴板部件拖到 Luno 自家页面的输入框里没反应」。自家 Activity 同样上报
 * 为 `TYPE_APPLICATION`，判据里**没有包名参与**，自身与第三方一视同仁。
 *
 * 自家 overlay 不是这条判据放行的：AOSP `AccessibilityWindowManager` 把
 * `TYPE_APPLICATION_OVERLAY` 映射成 `TYPE_SYSTEM`，`TYPE_ACCESSIBILITY_OVERLAY`
 * 映射成 `TYPE_ACCESSIBILITY_OVERLAY`，都被下面的用例钉住。
 */
class TextInserterWindowTest {

    @Test
    fun `本应用 Activity 的上报类型可作输入目标`() {
        assertTrue(TextInserter.isInputLocatableWindow(AccessibilityWindowInfo.TYPE_APPLICATION))
    }

    @Test
    fun `overlay 与系统窗口不能作输入目标`() {
        // 面板 / 悬浮球 / 悬浮卡：WindowManager.TYPE_APPLICATION_OVERLAY 的上报类型。
        assertFalse(TextInserter.isInputLocatableWindow(AccessibilityWindowInfo.TYPE_SYSTEM))
        // 识屏层 / 批注层：无障碍专用 overlay。
        assertFalse(TextInserter.isInputLocatableWindow(AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY))
        // 输入法窗口不是目标（只有它的焦点输入框才是）。
        assertFalse(TextInserter.isInputLocatableWindow(AccessibilityWindowInfo.TYPE_INPUT_METHOD))
        assertFalse(TextInserter.isInputLocatableWindow(AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER))
    }
}
