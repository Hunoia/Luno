package hunoia.luno.runtime.floatball

import hunoia.luno.config.model.WebCardPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

class WebCardGeometryTest {

    private val safe = WebCardSafeArea(top = 72, bottom = 120)

    @Test
    fun center_keepsCardInsideSafeArea() {
        val frame = WebCardGeometry.center(
            screenWidth = 1080,
            screenHeight = 2400,
            width = 900,
            height = 1500,
            safeArea = safe,
        )
        assertEquals(90, frame.x)
        assertEquals(426, frame.y)
        assertEquals(900, frame.width)
        assertEquals(1500, frame.height)
    }

    @Test
    fun restore_usesSavedNormalizedPlacement() {
        val frame = WebCardGeometry.restore(
            screenWidth = 1080,
            screenHeight = 2400,
            width = 900,
            height = 1500,
            placement = WebCardPlacement(x = 1f, y = 1f),
            safeArea = safe,
        )
        assertEquals(180, frame.x)
        assertEquals(780, frame.y)
    }

    @Test
    fun placement_roundTripsThroughRestore() {
        val frame = WebCardGeometry.restore(
            screenWidth = 1080,
            screenHeight = 2400,
            width = 900,
            height = 1500,
            placement = WebCardPlacement(x = 0.25f, y = 0.75f),
            safeArea = safe,
        )
        val placement = WebCardGeometry.placement(frame, 1080, 2400, safe)
        assertEquals(0.25f, placement.x, 0.001f)
        assertEquals(0.75f, placement.y, 0.001f)
    }

    @Test
    fun clamp_pullsHeaderBelowStatusBarAndIntoHorizontalBounds() {
        val frame = WebCardGeometry.clamp(
            WebCardFrame(x = 2000, y = -80, width = 900, height = 1500),
            screenWidth = 1080,
            screenHeight = 2400,
            safeArea = safe,
        )
        assertEquals(180, frame.x)
        assertEquals(72, frame.y)
    }

    @Test
    fun clamp_shrinksWindowWhenScreenBecomesSmaller() {
        val frame = WebCardGeometry.clamp(
            WebCardFrame(x = 0, y = 0, width = 900, height = 1500),
            screenWidth = 800,
            screenHeight = 900,
            safeArea = WebCardSafeArea(),
        )
        assertEquals(800, frame.width)
        assertEquals(900, frame.height)
    }

    @Test
    fun fitAboveIme_liftsOnlyWhenKeyboardWouldCoverCard() {
        val resting = WebCardFrame(x = 90, y = 426, width = 900, height = 1500)
        val frame = WebCardGeometry.fitAboveIme(resting, 800, 1080, 2400, safe)
        assertEquals(90, frame.x)
        assertEquals(100, frame.y)
        assertEquals(1500, frame.height)
    }

    @Test
    fun fitAboveIme_keepsPositionWhenCardAlreadyAboveKeyboard() {
        val resting = WebCardFrame(x = 90, y = 100, width = 900, height = 1200)
        val frame = WebCardGeometry.fitAboveIme(resting, 600, 1080, 2400, safe)
        assertEquals(resting, frame)
    }

    @Test
    fun fitAboveIme_shrinksTallCardToAvailableHeight() {
        val resting = WebCardFrame(x = 90, y = 426, width = 900, height = 2000)
        val frame = WebCardGeometry.fitAboveIme(resting, 800, 1080, 2400, safe)
        assertEquals(72, frame.y)
        assertEquals(1528, frame.height)
    }

    @Test
    fun snapToEdges_pullsCardsNearEitherSideToScreenEdge() {
        val left = WebCardGeometry.snapToEdges(
            WebCardFrame(x = 12, y = 400, width = 900, height = 1200),
            screenWidth = 1080,
            thresholdPx = 24,
        )
        assertEquals(0, left.x)

        val right = WebCardGeometry.snapToEdges(
            WebCardFrame(x = 168, y = 400, width = 900, height = 1200),
            screenWidth = 1080,
            thresholdPx = 24,
        )
        assertEquals(180, right.x)
    }

    @Test
    fun snapToEdges_leavesCardsInTheMiddleAndZeroThresholdAlone() {
        val middle = WebCardFrame(x = 90, y = 400, width = 900, height = 1200)
        assertEquals(middle, WebCardGeometry.snapToEdges(middle, 1080, thresholdPx = 24))
        assertEquals(middle, WebCardGeometry.snapToEdges(middle, 1080, thresholdPx = 0))
    }

    @Test
    fun snapToEdges_keepsVerticalAxisUntouched() {
        val frame = WebCardGeometry.snapToEdges(
            WebCardFrame(x = 0, y = 426, width = 900, height = 1500),
            screenWidth = 1080,
            thresholdPx = 24,
        )
        assertEquals(426, frame.y)
    }

    @Test
    fun fitAboveIme_withoutKeyboardLeavesFrameUntouched() {
        val resting = WebCardFrame(x = 90, y = 426, width = 900, height = 1500)
        assertEquals(resting, WebCardGeometry.fitAboveIme(resting, 0, 1080, 2400, safe))
    }
}
