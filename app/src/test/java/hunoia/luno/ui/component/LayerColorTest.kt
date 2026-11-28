package hunoia.luno.ui.component

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.LayerColorSetting
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.ui.theme.ContainerLayer
import hunoia.luno.ui.theme.defaultLayerColor
import hunoia.luno.ui.theme.layerColor
import hunoia.luno.ui.theme.settingOf
import hunoia.luno.ui.theme.shiftTone
import hunoia.luno.ui.theme.withLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 容器色阶（ui-guidelines §2.2 / §2.5）：默认映射、用户覆盖与 HCT 明度偏移的纯函数。
 * 不读 Compose 状态，JVM 直跑。
 */
class LayerColorTest {
    private val light: ColorScheme = lightColorScheme(
        surface = Color(0xFFFFF000),
        surfaceContainer = Color(0xFFEEDDCC),
        surfaceBright = Color(0xFFDDCCBB),
        surfaceContainerHigh = Color(0xFFCCCCCC),
        surfaceContainerHighest = Color(0xFFBBBBBB),
        surfaceVariant = Color(0xFFAAAAAA),
        primary = Color(0xFF6750A4),
    )
    private val dark: ColorScheme = darkColorScheme(
        surface = Color(0xFF111111),
        surfaceContainer = Color(0xFF222222),
        surfaceContainerHigh = Color(0xFF333333),
        surfaceContainerHighest = Color(0xFF444444),
        surfaceVariant = Color(0xFF555555),
    )

    @Test
    fun `默认映射遵循色阶表`() {
        assertEquals(light.surfaceContainer, defaultLayerColor(ContainerLayer.Page, dark = false, scheme = light))
        assertEquals(light.surfaceBright, defaultLayerColor(ContainerLayer.Card, dark = false, scheme = light))
        // 亮色抬升 = surfaceBright（曾用 Lowest 纯白，换色板后 sheet 发白）。
        assertEquals(light.surfaceBright, defaultLayerColor(ContainerLayer.Raised, dark = false, scheme = light))
        assertEquals(dark.surfaceContainerHigh, defaultLayerColor(ContainerLayer.Raised, dark = true, scheme = dark))
        assertEquals(light.surfaceContainerHighest, defaultLayerColor(ContainerLayer.Track, dark = false, scheme = light))
        assertEquals(dark.surfaceVariant, defaultLayerColor(ContainerLayer.Subtle, dark = true, scheme = dark))
    }

    @Test
    fun `零偏移不改颜色`() {
        val base = light.surfaceContainer
        assertEquals(base, base.shiftTone(0))
    }

    @Test
    fun `正偏移提亮负偏移压暗`() {
        val base = light.surfaceContainer
        assertNotEquals(base, base.shiftTone(12))
        assertNotEquals(base, base.shiftTone(-12))
        // HCT tone 单调对应 CIE L*：用相对亮度（Rec. 601 加权）做方向断言。
        fun luma(c: Color) = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
        assertEquals(true, luma(base.shiftTone(12)) > luma(base))
        assertEquals(true, luma(base.shiftTone(-12)) < luma(base))
    }

    @Test
    fun `明度偏移夹在 0 到 100`() {
        // 白色 +12 仍是白（tone 100 封顶）；纯黑 -12 仍是黑（tone 0 封底）。
        assertEquals(Color.White, Color.White.shiftTone(12))
        assertEquals(Color.Black, Color.Black.shiftTone(-12))
    }

    @Test
    fun `覆盖层按 spec 解析并叠加偏移`() {
        val spec = ColorSpec(
            source = ColorSource.Theme,
            themeKey = ThemeColorKey.Primary,
            customColor = light.primary.toArgb(),
        )
        val setting = LayerColorSetting(spec = spec, toneOffset = 0)
        assertEquals(light.primary, layerColor(ContainerLayer.Raised, setting, dark = false, scheme = light))
        // 同一 spec 叠正偏移：亮度必须变化。
        assertNotEquals(
            light.primary,
            layerColor(ContainerLayer.Raised, setting.copy(toneOffset = 6), dark = false, scheme = light),
        )
    }

    @Test
    fun `按层取值与写回`() {
        val colors = hunoia.luno.config.model.LayerColorsSetting()
        val setting = LayerColorSetting(toneOffset = 4)
        val updated = colors.withLayer(ContainerLayer.Track, setting)
        assertEquals(setting, updated.settingOf(ContainerLayer.Track))
        assertEquals(LayerColorSetting(), updated.settingOf(ContainerLayer.Page))
    }
}
