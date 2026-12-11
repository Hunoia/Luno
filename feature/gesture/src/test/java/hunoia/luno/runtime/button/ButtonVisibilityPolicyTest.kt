package hunoia.luno.runtime.button

import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.config.model.GestureButton
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.VisibilityCapsule
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.config.model.VisibilityScreen
import hunoia.luno.config.model.VisibilityTargetMode
import hunoia.luno.config.model.VisibilityTargets
import hunoia.luno.runtime.GestureRuntimeState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonVisibilityPolicyTest {

    private val button1 = GestureButton(id = "1")
    private val button2 = GestureButton(id = "2")

    private fun state(
        packageName: String = "com.example",
        lock: Boolean = false,
        launcher: Boolean = false,
        landscape: Boolean = false,
        keyboard: Boolean = false,
        screenOff: Boolean = false,
        hidden: Map<String, Long> = emptyMap(),
        nowMs: Long = 1_000L,
    ) = GestureRuntimeState(
        currentPackageName = packageName,
        isNowInLockScreenPage = lock,
        isLandscape = landscape,
        isInLauncher = launcher,
        isKeyboardInputActive = keyboard,
        isScreenOff = screenOff,
        hiddenGestureButtons = hidden,
        nowMs = nowMs,
    )

    private fun policy(
        profiles: List<VisibilityProfile>,
        state: GestureRuntimeState = state(),
        gestureEnabled: Boolean = true,
    ) = ButtonVisibilityPolicy(
        initialSettings = InitialSettings(
            gestureEnabled = gestureEnabled,
            buttonVisibility = ButtonVisibilitySettings(profiles),
        ),
        runtimeState = state,
    )

    @Test
    fun capsuleOutputs_doNotAffectVisibility() {
        val policy = policy(
            listOf(
                VisibilityProfile(
                    id = "p",
                    enterCapsule = VisibilityCapsule(text = "hi"),
                    exitCapsule = VisibilityCapsule(text = "bye"),
                ),
            ),
        )
        assertTrue(policy.shouldShow(button1))
    }

    @Test
    fun noProfiles_keepsButtonVisible() {
        val policy = policy(emptyList())
        assertTrue(policy.shouldShow(button1))
    }

    @Test
    fun appMatch_hidesOnlyTargetedButton() {
        val policy = policy(
            listOf(
                VisibilityProfile(
                    id = "p",
                    packageNames = setOf("com.example"),
                    visible = false,
                    mode = VisibilityTargetMode.ONLY,
                    targetIds = setOf("1"),
                ),
            ),
        )
        assertFalse(policy.shouldShow(button1))
        assertTrue(policy.shouldShow(button2))
    }

    @Test
    fun nonMatchingApp_keepsVisible() {
        val policy = policy(
            listOf(
                VisibilityProfile(id = "p", packageNames = setOf("com.other"), visible = false),
            ),
        )
        assertTrue(policy.shouldShow(button1))
    }

    @Test
    fun lastMatchingProfileWins() {
        val policy = policy(
            listOf(
                VisibilityProfile(id = "hide", packageNames = setOf("com.example"), visible = false),
                VisibilityProfile(id = "show", packageNames = setOf("com.example"), visible = true),
            ),
        )
        assertTrue(policy.shouldShow(button1))

        val reverse = policy(
            listOf(
                VisibilityProfile(id = "show", packageNames = setOf("com.example"), visible = true),
                VisibilityProfile(id = "hide", packageNames = setOf("com.example"), visible = false),
            ),
        )
        assertFalse(reverse.shouldShow(button1))
    }

    @Test
    fun laterProfileNotAffectingButton_doesNotResetEarlierDecision() {
        val policy = policy(
            listOf(
                VisibilityProfile(id = "hide1", visible = false, mode = VisibilityTargetMode.ONLY, targetIds = setOf("1")),
                VisibilityProfile(id = "hide2", visible = false, mode = VisibilityTargetMode.ONLY, targetIds = setOf("2")),
            ),
        )
        assertFalse(policy.shouldShow(button1))
        assertFalse(policy.shouldShow(button2))
    }

    @Test
    fun screenDimensionMatchesAndIsAndedWithApp() {
        val hideLandscape = VisibilityProfile(
            id = "landscape",
            screens = setOf(VisibilityScreen.LANDSCAPE),
            visible = false,
        )
        assertFalse(policy(listOf(hideLandscape), state(landscape = true)).shouldShow(button1))
        assertTrue(policy(listOf(hideLandscape), state(landscape = false)).shouldShow(button1))

        val hideInAppLandscape = hideLandscape.copy(packageNames = setOf("com.example"))
        assertFalse(policy(listOf(hideInAppLandscape), state(landscape = true)).shouldShow(button1))
        assertTrue(
            policy(listOf(hideInAppLandscape), state(packageName = "com.other", landscape = true))
                .shouldShow(button1),
        )
    }

    @Test
    fun screenDimensions_coverLockLauncherKeyboard() {
        val profile = VisibilityProfile(
            id = "screens",
            screens = setOf(
                VisibilityScreen.LOCK_SCREEN,
                VisibilityScreen.LAUNCHER,
                VisibilityScreen.KEYBOARD_INPUT,
            ),
            visible = false,
        )
        assertFalse(policy(listOf(profile), state(lock = true)).shouldShow(button1))
        assertFalse(policy(listOf(profile), state(launcher = true)).shouldShow(button1))
        assertFalse(policy(listOf(profile), state(keyboard = true)).shouldShow(button1))
        assertTrue(policy(listOf(profile), state()).shouldShow(button1))
    }

    @Test
    fun screenDimensions_coverScreenOff() {
        val profile = VisibilityProfile(
            id = "dims",
            screens = setOf(VisibilityScreen.SCREEN_OFF),
            visible = false,
        )
        assertFalse(policy(listOf(profile), state(screenOff = true)).shouldShow(button1))
        assertTrue(policy(listOf(profile), state()).shouldShow(button1))
    }

    @Test
    fun nullVisible_profileDoesNotTouchVisibility() {
        // 纯动作场景（visible=null）：不改显隐，也不打断前面场景已生效的隐藏。
        val hide = VisibilityProfile(id = "hide", visible = false)
        val pureAction = VisibilityProfile(id = "action", visible = null)
        assertFalse(policy(listOf(hide, pureAction)).shouldShow(button1))
        assertTrue(policy(listOf(pureAction)).shouldShow(button1))
    }

    @Test
    fun userDisabledBaselineCannotBeReopenedByProfile() {
        val disabled = GestureButton(id = "1", enabled = false)
        val policy = policy(listOf(VisibilityProfile(id = "show", visible = true)))
        assertFalse(policy.shouldShow(disabled))
    }

    @Test
    fun tempHideWinsOverProfile() {
        val policy = policy(
            listOf(VisibilityProfile(id = "show", visible = true)),
            state(hidden = mapOf("1" to 2_000L), nowMs = 1_000L),
        )
        assertFalse(policy.shouldShow(button1))
    }

    @Test
    fun exceptTarget_onlyExcludesListedButtons() {
        val policy = policy(
            listOf(
                VisibilityProfile(
                    id = "except",
                    visible = false,
                    mode = VisibilityTargetMode.EXCEPT,
                    targetIds = setOf("2"),
                ),
            ),
        )
        assertFalse(policy.shouldShow(button1))
        assertTrue(policy.shouldShow(button2))
    }

    @Test
    fun floatBallProfile_hidesOnlyBallWhenOnlySelected() {
        val profile = VisibilityProfile(
            id = "ball",
            visible = false,
            mode = VisibilityTargetMode.ONLY,
            targetIds = setOf(VisibilityTargets.FLOAT_BALL),
        )
        val settings = InitialSettings(buttonVisibility = ButtonVisibilitySettings(listOf(profile)))
        assertFalse(shouldShowSurface(VisibilityTargets.FLOAT_BALL, settings, state()))
        assertTrue(policy(listOf(profile)).shouldShow(button1))
    }

    @Test
    fun floatBallDefaultsVisibleWithoutProfile() {
        assertTrue(shouldShowSurface(VisibilityTargets.FLOAT_BALL, InitialSettings(), state()))
        assertTrue(shouldShowSurface(VisibilityTargets.NOTIFICATION_CAPSULE, InitialSettings(), state()))
        assertTrue(shouldShowSurface(VisibilityTargets.RESULT_CAPSULE, InitialSettings(), state()))
    }

    @Test
    fun surfaceTargetsAreIndependent() {
        val hideNotification = InitialSettings(
            buttonVisibility = ButtonVisibilitySettings(
                listOf(
                    VisibilityProfile(
                        id = "notification",
                        visible = false,
                        mode = VisibilityTargetMode.ONLY,
                        targetIds = setOf(VisibilityTargets.NOTIFICATION_CAPSULE),
                    ),
                ),
            ),
        )
        assertTrue(shouldShowSurface(VisibilityTargets.FLOAT_BALL, hideNotification, state()))
        assertFalse(shouldShowSurface(VisibilityTargets.NOTIFICATION_CAPSULE, hideNotification, state()))
        assertTrue(shouldShowSurface(VisibilityTargets.RESULT_CAPSULE, hideNotification, state()))

        val hideClipboard = InitialSettings(
            buttonVisibility = ButtonVisibilitySettings(
                listOf(
                    VisibilityProfile(
                        id = "clipboard",
                        visible = false,
                        mode = VisibilityTargetMode.ONLY,
                        targetIds = setOf(VisibilityTargets.RESULT_CAPSULE),
                    ),
                ),
            ),
        )
        assertTrue(shouldShowSurface(VisibilityTargets.FLOAT_BALL, hideClipboard, state()))
        assertTrue(shouldShowSurface(VisibilityTargets.NOTIFICATION_CAPSULE, hideClipboard, state()))
        assertFalse(shouldShowSurface(VisibilityTargets.RESULT_CAPSULE, hideClipboard, state()))
    }

    @Test
    fun floatBallShowProfileCannotBeatLaterHideProfile() {
        val settings = InitialSettings(
            buttonVisibility = ButtonVisibilitySettings(
                listOf(
                    VisibilityProfile(id = "show", visible = true),
                    VisibilityProfile(id = "hide", visible = false),
                ),
            ),
        )
        assertFalse(shouldShowSurface(VisibilityTargets.FLOAT_BALL, settings, state()))
    }

    @Test
    fun gestureDisabled_hidesEverything() {
        val policy = policy(
            listOf(VisibilityProfile(id = "show", visible = true)),
            gestureEnabled = false,
        )
        assertFalse(policy.shouldShow(button1))
    }
}
