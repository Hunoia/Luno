package hunoia.luno.runtime.button

import hunoia.luno.config.model.ButtonVisibilitySettings
import hunoia.luno.config.model.VisibilityCapsule
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.config.model.VisibilityScreen
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.runtime.core.GestureRuntimeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 条件胶囊的求值：命中即出现、离开即撤，多条并存，禁用 / 空文案 / 总闸关闭都不出现。 */
class SceneCapsuleTest {

    private fun state(
        packageName: String = "com.example",
        landscape: Boolean = false,
        keyboard: Boolean = false,
    ) = GestureRuntimeState(
        currentPackageName = packageName,
        isNowInLockScreenPage = false,
        isLandscape = landscape,
        isInLauncher = false,
        isKeyboardInputActive = keyboard,
        hiddenGestureButtons = emptyMap(),
    )

    private fun profile(
        id: String = "p",
        packageName: String? = null,
        screens: Set<VisibilityScreen> = emptySet(),
        capsule: VisibilityCapsule? = VisibilityCapsule(text = "hi"),
        enabled: Boolean = true,
    ) = VisibilityProfile(
        id = id,
        enabled = enabled,
        packageNames = packageName?.let { setOf(it) } ?: emptySet(),
        screens = screens,
        capsule = capsule,
    )

    private fun active(
        vararg profiles: VisibilityProfile,
        gestureEnabled: Boolean = true,
        state: GestureRuntimeState = state(),
    ) = activeSceneCapsules(gestureEnabled, ButtonVisibilitySettings(profiles.toList()), state)

    @Test
    fun matchedProfile_showsCapsule() {
        val action = StoredAction.of("a")
        val out = active(profile(id = "s", capsule = VisibilityCapsule(text = "{app}", clickAction = action)))
        assertEquals(listOf(SceneCapsuleEntry("s", "{app}", action)), out)
    }

    @Test
    fun packageMismatch_hidesCapsule() {
        assertEquals(emptyList<SceneCapsuleEntry>(), active(profile(packageName = "com.other")))
    }

    @Test
    fun screenDimension_isAndedWithPackage() {
        val p = profile(packageName = "com.example", screens = setOf(VisibilityScreen.LANDSCAPE))
        assertTrue(active(p, state = state(landscape = false)).isEmpty())
        assertEquals(1, active(p, state = state(landscape = true)).size)
    }

    @Test
    fun disabledProfile_neverShows() {
        assertTrue(active(profile(enabled = false)).isEmpty())
    }

    @Test
    fun gestureDisabled_showsNothing() {
        assertTrue(active(profile(), gestureEnabled = false).isEmpty())
    }

    @Test
    fun missingOrBlankCapsule_skipped() {
        assertTrue(active(profile(capsule = null)).isEmpty())
        assertTrue(active(profile(capsule = VisibilityCapsule(text = "  "))).isEmpty())
    }

    @Test
    fun multipleMatches_keepProfileOrder() {
        val out = active(profile(id = "a"), profile(id = "b"))
        assertEquals(listOf("a", "b"), out.map { it.profileId })
    }

    @Test
    fun capsuleIndependentOfVisibilityEffect() {
        // visible = false 只是显隐效果，不影响胶囊是否显示。
        val p = profile().copy(visible = false)
        assertEquals(1, active(p).size)
    }
}
