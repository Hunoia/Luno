package hunoia.luno.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.InternalMaterialKolorApi
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeCmf
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.config.model.alert.rainbowRing
import hunoia.luno.config.model.appearance.ThemeContrast
import hunoia.luno.config.model.appearance.ThemePaletteSetting
import hunoia.luno.config.model.appearance.ThemeVariant

/**
 * 色板 → M3 `ColorScheme`：单 seed 走 HCT / tonal palette，再铺满全部语义角色。
 *
 * 色板第 `seedIndex` 色作 seed（越界 clamp 回色板范围）；风格（[ThemeVariant]）与
 * 对比度（[ThemeContrast]）由主题设置选择。彩虹色板没有单 seed（主题选择器会禁用），
 * 兜底取彩虹环首色，保证任何数据都不空主题。结果只依赖输入与明暗，可缓存。
 */
@OptIn(InternalMaterialKolorApi::class)
object LunoPaletteScheme {

    fun seedOf(palette: AlertPalette): Int {
        val rgb = palette.colors.firstOrNull()
            ?: palette.rainbowRing().firstOrNull()
            ?: 0xFF6750A4.toInt()
        return rgb or 0xFF000000.toInt()
    }

    /** 色板内第 [index] 色的 ARGB；越界 clamp 回范围，空色表回退首色。 */
    private fun seedAt(palette: AlertPalette, index: Int): Int {
        val colors = palette.colors.ifEmpty { palette.rainbowRing() }
        if (colors.isEmpty()) return seedOf(palette)
        return colors[index.coerceIn(0, colors.lastIndex)] or 0xFF000000.toInt()
    }

    /** 色板环上 [index] 的下一色（首尾回绕）；单色色板返回同色。 */
    private fun nextSeedAt(palette: AlertPalette, index: Int): Int {
        val colors = palette.colors.ifEmpty { palette.rainbowRing() }
        if (colors.size < 2) return seedAt(palette, index)
        val clamped = index.coerceIn(0, colors.lastIndex)
        return colors[(clamped + 1) % colors.size] or 0xFF000000.toInt()
    }

    fun schemeFor(
        palette: AlertPalette,
        dark: Boolean,
        variant: ThemeVariant = ThemeVariant.TonalSpot,
        contrast: ThemeContrast = ThemeContrast.Standard,
        seedIndex: Int = 0,
    ): ColorScheme = schemeForSeed(
        seedArgb = seedAt(palette, seedIndex),
        dark = dark,
        variant = variant,
        contrast = contrast,
        secondarySeedArgb = nextSeedAt(palette, seedIndex),
    )

    fun schemeForSeed(
        seedArgb: Int,
        dark: Boolean,
        variant: ThemeVariant = ThemeVariant.TonalSpot,
        contrast: ThemeContrast = ThemeContrast.Standard,
        /** CMF 双源副色（色板环上下一色）；非 CMF 忽略。 */
        secondarySeedArgb: Int? = null,
    ): ColorScheme {
        val source = Hct.fromInt(seedArgb or 0xFF000000.toInt())
        val level = contrast.level
        val scheme = when (variant) {
            ThemeVariant.Cmf -> SchemeCmf(
                sourceColorHctList = listOf(
                    source,
                    // 副源：色板下一色（首尾回绕）；单色色板退化成同色（SchemeCmf 自行处理）。
                    Hct.fromInt(secondarySeedArgb ?: (seedArgb or 0xFF000000.toInt())),
                ),
                isDark = dark,
                contrastLevel = level,
            )

            ThemeVariant.Vibrant -> SchemeVibrant(source, dark, level)

            ThemeVariant.Expressive -> SchemeExpressive(source, dark, level)

            ThemeVariant.Neutral -> SchemeNeutral(source, dark, level)

            ThemeVariant.Fidelity -> SchemeFidelity(source, dark, level)

            ThemeVariant.Content -> SchemeContent(source, dark, level)

            ThemeVariant.Rainbow -> SchemeRainbow(source, dark, level)

            ThemeVariant.FruitSalad -> SchemeFruitSalad(source, dark, level)

            ThemeVariant.Monochrome -> SchemeMonochrome(source, dark, level)

            ThemeVariant.TonalSpot -> SchemeTonalSpot(source, dark, level)
        }
        val md = MaterialDynamicColors()
        fun c(color: DynamicColor): Color = Color(scheme.getArgb(color))

        return if (dark) {
            darkColorScheme(
                primary = c(md.primary),
                onPrimary = c(md.onPrimary),
                primaryContainer = c(md.primaryContainer),
                onPrimaryContainer = c(md.onPrimaryContainer),
                inversePrimary = c(md.inversePrimary),
                secondary = c(md.secondary),
                onSecondary = c(md.onSecondary),
                secondaryContainer = c(md.secondaryContainer),
                onSecondaryContainer = c(md.onSecondaryContainer),
                tertiary = c(md.tertiary),
                onTertiary = c(md.onTertiary),
                tertiaryContainer = c(md.tertiaryContainer),
                onTertiaryContainer = c(md.onTertiaryContainer),
                background = c(md.background),
                onBackground = c(md.onBackground),
                surface = c(md.surface),
                onSurface = c(md.onSurface),
                surfaceVariant = c(md.surfaceVariant),
                onSurfaceVariant = c(md.onSurfaceVariant),
                surfaceTint = c(md.surfaceTint),
                inverseSurface = c(md.inverseSurface),
                inverseOnSurface = c(md.inverseOnSurface),
                error = c(md.error),
                onError = c(md.onError),
                errorContainer = c(md.errorContainer),
                onErrorContainer = c(md.onErrorContainer),
                outline = c(md.outline),
                outlineVariant = c(md.outlineVariant),
                scrim = c(md.scrim),
                surfaceBright = c(md.surfaceBright),
                surfaceDim = c(md.surfaceDim),
                surfaceContainer = c(md.surfaceContainer),
                surfaceContainerHigh = c(md.surfaceContainerHigh),
                surfaceContainerHighest = c(md.surfaceContainerHighest),
                surfaceContainerLow = c(md.surfaceContainerLow),
                surfaceContainerLowest = c(md.surfaceContainerLowest),
                primaryFixed = c(md.primaryFixed),
                primaryFixedDim = c(md.primaryFixedDim),
                onPrimaryFixed = c(md.onPrimaryFixed),
                onPrimaryFixedVariant = c(md.onPrimaryFixedVariant),
                secondaryFixed = c(md.secondaryFixed),
                secondaryFixedDim = c(md.secondaryFixedDim),
                onSecondaryFixed = c(md.onSecondaryFixed),
                onSecondaryFixedVariant = c(md.onSecondaryFixedVariant),
                tertiaryFixed = c(md.tertiaryFixed),
                tertiaryFixedDim = c(md.tertiaryFixedDim),
                onTertiaryFixed = c(md.onTertiaryFixed),
                onTertiaryFixedVariant = c(md.onTertiaryFixedVariant),
            )
        } else {
            lightColorScheme(
                primary = c(md.primary),
                onPrimary = c(md.onPrimary),
                primaryContainer = c(md.primaryContainer),
                onPrimaryContainer = c(md.onPrimaryContainer),
                inversePrimary = c(md.inversePrimary),
                secondary = c(md.secondary),
                onSecondary = c(md.onSecondary),
                secondaryContainer = c(md.secondaryContainer),
                onSecondaryContainer = c(md.onSecondaryContainer),
                tertiary = c(md.tertiary),
                onTertiary = c(md.onTertiary),
                tertiaryContainer = c(md.tertiaryContainer),
                onTertiaryContainer = c(md.onTertiaryContainer),
                background = c(md.background),
                onBackground = c(md.onBackground),
                surface = c(md.surface),
                onSurface = c(md.onSurface),
                surfaceVariant = c(md.surfaceVariant),
                onSurfaceVariant = c(md.onSurfaceVariant),
                surfaceTint = c(md.surfaceTint),
                inverseSurface = c(md.inverseSurface),
                inverseOnSurface = c(md.inverseOnSurface),
                error = c(md.error),
                onError = c(md.onError),
                errorContainer = c(md.errorContainer),
                onErrorContainer = c(md.onErrorContainer),
                outline = c(md.outline),
                outlineVariant = c(md.outlineVariant),
                scrim = c(md.scrim),
                surfaceBright = c(md.surfaceBright),
                surfaceDim = c(md.surfaceDim),
                surfaceContainer = c(md.surfaceContainer),
                surfaceContainerHigh = c(md.surfaceContainerHigh),
                surfaceContainerHighest = c(md.surfaceContainerHighest),
                surfaceContainerLow = c(md.surfaceContainerLow),
                surfaceContainerLowest = c(md.surfaceContainerLowest),
                primaryFixed = c(md.primaryFixed),
                primaryFixedDim = c(md.primaryFixedDim),
                onPrimaryFixed = c(md.onPrimaryFixed),
                onPrimaryFixedVariant = c(md.onPrimaryFixedVariant),
                secondaryFixed = c(md.secondaryFixed),
                secondaryFixedDim = c(md.secondaryFixedDim),
                onSecondaryFixed = c(md.onSecondaryFixed),
                onSecondaryFixedVariant = c(md.onSecondaryFixedVariant),
                tertiaryFixed = c(md.tertiaryFixed),
                tertiaryFixedDim = c(md.tertiaryFixedDim),
                onTertiaryFixed = c(md.onTertiaryFixed),
                onTertiaryFixedVariant = c(md.onTertiaryFixedVariant),
            )
        }
    }

    /** id → 色板定义：内置优先，其次素材库自定义；找不到返回 null。 */
    fun paletteById(
        id: String?,
        customPalettes: List<AlertPalette> = UiAppearance.customPalettes,
    ): AlertPalette? {
        if (id == null) return null
        return BuiltinAlertPalettes.builtin(id) ?: customPalettes.firstOrNull { it.id == id }
    }

    /** 主题设置 → 实际色板；System / 找不到都返回 null（调用方走动态取色）。 */
    fun resolve(
        settings: ThemePaletteSetting,
        customPalettes: List<AlertPalette> = UiAppearance.customPalettes,
    ): AlertPalette? {
        if (settings.mode != hunoia.luno.config.model.appearance.ThemeMode.Palette) return null
        return paletteById(settings.paletteId, customPalettes)
    }
}
