package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WebCardSettingsTest {
    @Test
    fun perOrientationAccessors() {
        val settings =
            WebCardSettings(
                portraitWidthDp = 360f,
                portraitHeightDp = 640f,
                landscapeWidthDp = 640f,
                landscapeHeightDp = 360f,
            )
        assertEquals(360f, settings.widthDp(landscape = false), 0f)
        assertEquals(640f, settings.heightDp(landscape = false), 0f)
        assertEquals(640f, settings.widthDp(landscape = true), 0f)
        assertEquals(360f, settings.heightDp(landscape = true), 0f)
    }

    @Test
    fun withSize_writesOnlyRequestedOrientation() {
        val base = WebCardSettings()
        val portrait = base.withSize(landscape = false, widthDp = 400f, heightDp = 700f)
        assertEquals(400f, portrait.portraitWidthDp, 0f)
        assertEquals(700f, portrait.portraitHeightDp, 0f)
        assertEquals(base.landscapeWidthDp, portrait.landscapeWidthDp, 0f)
        assertEquals(base.landscapeHeightDp, portrait.landscapeHeightDp, 0f)

        val landscape = base.withSize(landscape = true, widthDp = 800f, heightDp = 500f)
        assertEquals(base.portraitWidthDp, landscape.portraitWidthDp, 0f)
        assertEquals(base.portraitHeightDp, landscape.portraitHeightDp, 0f)
        assertEquals(800f, landscape.landscapeWidthDp, 0f)
        assertEquals(500f, landscape.landscapeHeightDp, 0f)
    }

    @Test
    fun coerced_clampsOutOfRangeSizes() {
        val coerced =
            WebCardSettings(
                portraitWidthDp = 10f,
                portraitHeightDp = 99999f,
                landscapeWidthDp = -5f,
                landscapeHeightDp = 0f,
            ).coerced()
        assertEquals(WebCardWidthRange.start, coerced.portraitWidthDp, 0f)
        assertEquals(WebCardHeightRange.endInclusive, coerced.portraitHeightDp, 0f)
        assertEquals(WebCardWidthRange.start, coerced.landscapeWidthDp, 0f)
        assertEquals(WebCardHeightRange.start, coerced.landscapeHeightDp, 0f)
    }

    @Test
    fun coerced_keepsValidValuesUntouched() {
        val valid =
            WebCardSettings(
                portraitWidthDp = 360f,
                portraitHeightDp = 640f,
                landscapeWidthDp = 640f,
                landscapeHeightDp = 360f,
            )
        assertEquals(valid, valid.coerced())
    }

    @Test
    fun placement_defaultsToCenter() {
        val settings = WebCardSettings()
        assertEquals(0.5f, settings.placement(landscape = false).x, 0f)
        assertEquals(0.5f, settings.placement(landscape = false).y, 0f)
        assertEquals(0.5f, settings.placement(landscape = true).x, 0f)
        assertEquals(0.5f, settings.placement(landscape = true).y, 0f)
    }

    @Test
    fun withPlacement_writesOnlyRequestedOrientation() {
        val base = WebCardSettings()
        val portrait = base.withPlacement(landscape = false, WebCardPlacement(x = 0.2f, y = 0.8f))
        assertEquals(0.2f, portrait.portraitPlacement.x, 0f)
        assertEquals(0.8f, portrait.portraitPlacement.y, 0f)
        assertEquals(base.landscapePlacement, portrait.landscapePlacement)

        val landscape = base.withPlacement(landscape = true, WebCardPlacement(x = 0.9f, y = 0.1f))
        assertEquals(base.portraitPlacement, landscape.portraitPlacement)
        assertEquals(0.9f, landscape.landscapePlacement.x, 0f)
        assertEquals(0.1f, landscape.landscapePlacement.y, 0f)
    }

    @Test
    fun coerced_clampsOutOfRangePlacements() {
        val coerced =
            WebCardSettings(
                portraitPlacement = WebCardPlacement(x = -1f, y = 2f),
                landscapePlacement = WebCardPlacement(x = 3f, y = -4f),
            ).coerced()
        assertEquals(0f, coerced.portraitPlacement.x, 0f)
        assertEquals(1f, coerced.portraitPlacement.y, 0f)
        assertEquals(1f, coerced.landscapePlacement.x, 0f)
        assertEquals(0f, coerced.landscapePlacement.y, 0f)
    }
}
