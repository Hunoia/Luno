package hunoia.luno.widget

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.glance.unit.ColorProvider
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.ui.theme.LunoPaletteScheme
import hunoia.luno.ui.theme.UiAppearance
import hunoia.luno.ui.theme.resolveColor

/**
 * 应用色板解析出的 day / night 两套 `ColorScheme`，供部件把「主题角色色」还原成应用内看到的颜色。
 *
 * 部件默认的 `GlanceTheme.colors` 是**系统 Material You 动态色**，与应用内按色板生成的 scheme
 * 不是同一套；主题角色色（如 tertiaryContainer）因此会出现「应用里绿、桌面黄」。
 * 非 System 主题时用这里的两套 scheme 解析，System 模式仍走 Glance 动态色。
 */
internal class WidgetThemeSchemes(
    val day: ColorScheme,
    val night: ColorScheme,
) {
    /** 主题角色 → Glance day/night ColorProvider（切换深浅色由宿主即时生效）。 */
    fun roleColor(key: ThemeColorKey): ColorProvider =
        androidx.glance.color.ColorProvider(key.resolveColor(day), key.resolveColor(night))
}

/**
 * 读进程级外观设置生成应用 scheme；`System`（跟随系统）返回 null，调用方回退 Glance 动态色。
 *
 * `UiAppearance.settings` / `customPalettes` 由 `App` 订阅配置流写入；主题或自定义色板变化时
 * 由 `WidgetSync.refreshAll` 触发重绘。
 */
@Composable
internal fun rememberWidgetThemeSchemes(): WidgetThemeSchemes? {
    val appearance = UiAppearance.settings
    val customPalettes = UiAppearance.customPalettes
    return remember(appearance.theme, customPalettes) {
        val palette = LunoPaletteScheme.resolve(appearance.theme, customPalettes) ?: return@remember null
        WidgetThemeSchemes(
            day = LunoPaletteScheme.schemeFor(
                palette = palette,
                dark = false,
                variant = appearance.theme.variant,
                contrast = appearance.theme.contrast,
                seedIndex = appearance.theme.seedIndex,
            ),
            night = LunoPaletteScheme.schemeFor(
                palette = palette,
                dark = true,
                variant = appearance.theme.variant,
                contrast = appearance.theme.contrast,
                seedIndex = appearance.theme.seedIndex,
            ),
        )
    }
}
