package hunoia.luno.floatball.settings.alert

import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertLibraryExport
import hunoia.luno.config.model.alert.AlertLibraryExportVersion
import hunoia.luno.config.model.alert.containsPalette
import java.util.UUID

internal const val AlertLibraryImportMaxPresets = 200
internal const val AlertLibraryImportMaxPalettes = 100
internal const val AlertLibraryImportMaxBytes = 2 * 1024 * 1024

internal fun AlertLibrary.toExport(now: Long): AlertLibraryExport = AlertLibraryExport(
    exportedAt = now,
    palettes = palettes,
    presets = presets,
    // 收藏跟库走；最近使用是本机习惯，不导出。
    favoritePaletteIds = favoritePaletteIds,
)

/**
 * 合并导入：调色板先合并（冲突 id 重建，名称去重），再把预设里的调色板引用改到新 id。
 *
 * 返回合并后的库；[AlertLibraryExport] 不合法（版本更高 / 空）时返回 null。
 */
internal fun AlertLibrary.mergeImport(export: AlertLibraryExport): AlertLibrary? {
    if (export.schemaVersion > AlertLibraryExportVersion) return null
    // 外部文件不可信：一份素材库不可能有上千个预设。
    if (export.presets.size > AlertLibraryImportMaxPresets) return null
    if (export.palettes.size > AlertLibraryImportMaxPalettes) return null
    if (export.presets.isEmpty() && export.palettes.isEmpty()) return this

    val paletteIdMap = HashMap<String, String>()
    val paletteNames = palettes.map { it.name }.toMutableList()
    val newPalettes = palettes.toMutableList()
    val seenPaletteIds = palettes.mapTo(mutableSetOf()) { it.id }
    export.palettes.forEach { incoming ->
        // 同时对本机已有 id 与本次导入内已出现的 id 查重，避免导入文件内重复 id 留下两份。
        val id = if (incoming.id in seenPaletteIds) {
            "custom_${UUID.randomUUID()}".also { newId -> paletteIdMap[incoming.id] = newId }
        } else {
            incoming.id
        }
        seenPaletteIds += id
        newPalettes += incoming.copy(id = id, name = uniquePresetName(incoming.name, paletteNames))
        paletteNames += newPalettes.last().name
    }

    val presetNames = presets.map { it.name }.toMutableList()
    val imported = export.presets.map { preset ->
        val mappedLayers = preset.layers.map { layer ->
            layer.copy(
                id = "layer_${UUID.randomUUID()}",
                color = layer.color.copy(
                    paletteId = layer.color.paletteId?.let { paletteIdMap[it] ?: it },
                ),
            )
        }
        val name = uniquePresetName(preset.name, presetNames)
        presetNames += name
        preset.copy(
            id = "user_${UUID.randomUUID()}",
            name = name,
            paletteId = preset.paletteId?.let { paletteIdMap[it] ?: it },
            layers = mappedLayers,
        )
    }
    val merged = copy(palettes = newPalettes, presets = presets + imported)
    // 收藏 id 跟调色板 id 一起重映射；外部文件里指向不存在调色板的 id 直接丢掉。
    val mergedFavorites = (
        favoritePaletteIds + export.favoritePaletteIds.map { paletteIdMap[it] ?: it }
        ).distinct().filter { merged.containsPalette(it) }
    return merged.copy(favoritePaletteIds = mergedFavorites)
}
