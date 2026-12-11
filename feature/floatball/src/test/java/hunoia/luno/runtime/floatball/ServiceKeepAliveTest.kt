package hunoia.luno.runtime.floatball

import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.VisibilityCapsule
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.config.model.recognition.RecognitionSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 保活判据：球 / 通知胶囊 / 直执行规则 / 场景胶囊 / 临时悬浮窗。 */
class ServiceKeepAliveTest {

    private fun shouldStop(
        gestureEnabled: Boolean = true,
        settings: FloatBallSettings = FloatBallSettings(),
        recognition: RecognitionSettings = RecognitionSettings(rules = emptyList()),
        visibility: ButtonVisibilitySettings = ButtonVisibilitySettings(),
        overlayPending: Boolean = false,
    ) = shouldStopFloatBallService(
        gestureEnabled = gestureEnabled,
        settings = settings,
        recognition = recognition,
        visibility = visibility,
        overlayPending = overlayPending,
    )

    @Test
    fun `no features and no overlay stops`() {
        assertTrue(shouldStop(settings = FloatBallSettings(enabled = false)))
    }

    @Test
    fun `scene capsule keeps the host alive`() {
        val visibility = ButtonVisibilitySettings(
            profiles = listOf(
                VisibilityProfile(
                    id = "scene",
                    enterCapsule = VisibilityCapsule(text = "hi"),
                ),
            ),
        )
        assertFalse(
            shouldStop(
                settings = FloatBallSettings(enabled = false),
                visibility = visibility,
            ),
        )
    }

    @Test
    fun `disabled scene capsule does not keep the host alive`() {
        val visibility = ButtonVisibilitySettings(
            profiles = listOf(
                VisibilityProfile(
                    id = "scene",
                    enabled = false,
                    enterCapsule = VisibilityCapsule(text = "hi"),
                ),
            ),
        )
        assertTrue(
            shouldStop(
                settings = FloatBallSettings(enabled = false),
                visibility = visibility,
            ),
        )
    }

    @Test
    fun `pending overlay keeps the host alive`() {
        assertFalse(shouldStop(settings = FloatBallSettings(enabled = false), overlayPending = true))
    }

    @Test
    fun `gesture master switch off always stops`() {
        assertTrue(shouldStop(gestureEnabled = false))
    }
}
