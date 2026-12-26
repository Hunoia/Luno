package hunoia.luno.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.toColorSpec
import org.junit.Assert.assertEquals
import org.junit.Test

/** 颜色选择落盘：主题色只存角色，不写解析快照。 */
class ColorSelectionTest {

    @Test
    fun `theme selection stores role without argb snapshot`() {
        val spec = ColorSelection.Theme(ThemeColorKey.Primary).toColorSpec()
        assertEquals(ColorSource.Theme, spec.source)
        assertEquals(ThemeColorKey.Primary, spec.themeKey)
        assertEquals(0, spec.customColor)
    }

    @Test
    fun `custom selection stores its argb`() {
        val color = Color(0xFFABCDEF)
        val spec = ColorSelection.Custom(color).toColorSpec()
        assertEquals(ColorSource.Custom, spec.source)
        assertEquals(color.toArgb(), spec.customColor)
    }
}
