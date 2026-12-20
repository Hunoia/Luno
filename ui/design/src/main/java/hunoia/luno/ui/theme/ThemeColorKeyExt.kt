package hunoia.luno.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.design.R

@get:StringRes
val ThemeColorKey.displayNameRes: Int
    get() = when (this) {
        ThemeColorKey.Primary -> R.string.theme_color_primary
        ThemeColorKey.PrimaryContainer -> R.string.theme_color_primary_container
        ThemeColorKey.Secondary -> R.string.theme_color_secondary
        ThemeColorKey.SecondaryContainer -> R.string.theme_color_secondary_container
        ThemeColorKey.Tertiary -> R.string.theme_color_tertiary
        ThemeColorKey.TertiaryContainer -> R.string.theme_color_tertiary_container
        ThemeColorKey.Surface -> R.string.theme_color_surface
        ThemeColorKey.SurfaceVariant -> R.string.theme_color_surface_variant
        ThemeColorKey.OnSurface -> R.string.theme_color_on_surface
        ThemeColorKey.OnSurfaceVariant -> R.string.theme_color_on_surface_variant
        ThemeColorKey.Outline -> R.string.theme_color_outline
        ThemeColorKey.OutlineVariant -> R.string.theme_color_outline_variant
        ThemeColorKey.SurfaceContainerLow -> R.string.theme_color_surface_container_low
        ThemeColorKey.SurfaceContainer -> R.string.theme_color_surface_container
        ThemeColorKey.SurfaceContainerHigh -> R.string.theme_color_surface_container_high
        ThemeColorKey.SurfaceContainerHighest -> R.string.theme_color_surface_container_highest
    }

@androidx.compose.runtime.Composable
fun ThemeColorKey.resolveColor(): Color = when (this) {
    ThemeColorKey.Primary -> MaterialTheme.colorScheme.primary
    ThemeColorKey.PrimaryContainer -> MaterialTheme.colorScheme.primaryContainer
    ThemeColorKey.Secondary -> MaterialTheme.colorScheme.secondary
    ThemeColorKey.SecondaryContainer -> MaterialTheme.colorScheme.secondaryContainer
    ThemeColorKey.Tertiary -> MaterialTheme.colorScheme.tertiary
    ThemeColorKey.TertiaryContainer -> MaterialTheme.colorScheme.tertiaryContainer
    ThemeColorKey.Surface -> MaterialTheme.colorScheme.surface
    ThemeColorKey.SurfaceVariant -> MaterialTheme.colorScheme.surfaceVariant
    ThemeColorKey.OnSurface -> MaterialTheme.colorScheme.onSurface
    ThemeColorKey.OnSurfaceVariant -> MaterialTheme.colorScheme.onSurfaceVariant
    ThemeColorKey.Outline -> MaterialTheme.colorScheme.outline
    ThemeColorKey.OutlineVariant -> MaterialTheme.colorScheme.outlineVariant
    ThemeColorKey.SurfaceContainerLow -> MaterialTheme.colorScheme.surfaceContainerLow
    ThemeColorKey.SurfaceContainer -> MaterialTheme.colorScheme.surfaceContainer
    ThemeColorKey.SurfaceContainerHigh -> MaterialTheme.colorScheme.surfaceContainerHigh
    ThemeColorKey.SurfaceContainerHighest -> MaterialTheme.colorScheme.surfaceContainerHighest
}

fun ThemeColorKey.resolveColor(scheme: ColorScheme): Color = when (this) {
    ThemeColorKey.Primary -> scheme.primary
    ThemeColorKey.PrimaryContainer -> scheme.primaryContainer
    ThemeColorKey.Secondary -> scheme.secondary
    ThemeColorKey.SecondaryContainer -> scheme.secondaryContainer
    ThemeColorKey.Tertiary -> scheme.tertiary
    ThemeColorKey.TertiaryContainer -> scheme.tertiaryContainer
    ThemeColorKey.Surface -> scheme.surface
    ThemeColorKey.SurfaceVariant -> scheme.surfaceVariant
    ThemeColorKey.OnSurface -> scheme.onSurface
    ThemeColorKey.OnSurfaceVariant -> scheme.onSurfaceVariant
    ThemeColorKey.Outline -> scheme.outline
    ThemeColorKey.OutlineVariant -> scheme.outlineVariant
    ThemeColorKey.SurfaceContainerLow -> scheme.surfaceContainerLow
    ThemeColorKey.SurfaceContainer -> scheme.surfaceContainer
    ThemeColorKey.SurfaceContainerHigh -> scheme.surfaceContainerHigh
    ThemeColorKey.SurfaceContainerHighest -> scheme.surfaceContainerHighest
}

@Composable
fun resolveColor(source: ColorSource, themeKey: ThemeColorKey, customColor: Int): Color = when (source) {
    ColorSource.Custom -> Color(customColor)
    ColorSource.Theme -> themeKey.resolveColor()
}

/** 按颜色来源解析为具体颜色；主题色用传入的 [scheme] 实时解析。 */
fun ColorSpec.toColor(scheme: ColorScheme): Color = when (source) {
    ColorSource.Custom -> Color(customColor)
    ColorSource.Theme -> themeKey.resolveColor(scheme)
}

@Composable
fun ColorSpec.toColor(): Color = toColor(MaterialTheme.colorScheme)

/**
 * 触钮 / 子手势 / 悬浮球的标记色：未设置（透明）时跟随主题主色，
 * 与历史 `GestureButton.color == 0` 的语义一致。
 */
fun ColorSpec.toMarkColor(scheme: ColorScheme, alpha: Float = 1f): Color = if (isUnset) scheme.primary.copy(alpha = alpha) else toColor(scheme)

@Composable
fun ColorSpec.toMarkColor(alpha: Float = 1f): Color = toMarkColor(MaterialTheme.colorScheme, alpha)

/** 非组合场景（通知 / 原生视图）按当前应用外观与系统深浅色解析出实际 [ColorScheme]。 */
fun appColorScheme(context: Context): ColorScheme {
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val appearance = UiAppearance.settings
    val palette = LunoPaletteScheme.resolve(appearance.theme, UiAppearance.customPalettes)
    return if (palette != null) {
        LunoPaletteScheme.schemeFor(
            palette = palette,
            dark = dark,
            variant = appearance.theme.variant,
            contrast = appearance.theme.contrast,
            seedIndex = appearance.theme.seedIndex,
        )
    } else if (dark) {
        dynamicDarkColorScheme(context)
    } else {
        dynamicLightColorScheme(context)
    }
}

/**
 * 非组合场景把 [ColorSpec] 解析成 ARGB：未设置（透明）沿用主题主色，
 * 与渲染端的 `toMarkColor` 同一口径（通知 / 原生视图用）。
 */
fun ColorSpec.resolveArgb(context: Context): Int {
    val scheme = appColorScheme(context)
    return if (isUnset) scheme.primary.toArgb() else toColor(scheme).toArgb()
}
