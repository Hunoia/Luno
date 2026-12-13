package hunoia.luno.domain.tune

import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.appearance.ThemeMode

/**
 * 把主题切到某套调色板：调色板库卡片、查看页菜单、外观设置共用同一份写入。
 *
 * 放在 `:core:data`：它是配置写入，不属于任何一页；`:app` 与各 feature 模块都能用，
 * 避免每个入口各抄一遍「改成 Palette 模式 + 夹住 seedIndex」。
 */
suspend fun applyPaletteTheme(paletteId: String) {
    val current = TuneConfig.latestAdvanced().ui.theme
    TuneConfig.updateAdvanced { advanced ->
        advanced.copy(
            ui = advanced.ui.copy(
                theme = current.copy(
                    mode = ThemeMode.Palette,
                    paletteId = paletteId,
                    seedIndex = current.seedIndex.coerceIn(
                        0,
                        AlertLimits.MaxPaletteColors - 1,
                    ),
                ),
            ),
        )
    }
}
