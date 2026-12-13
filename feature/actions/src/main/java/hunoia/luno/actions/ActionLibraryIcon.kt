package hunoia.luno.actions

import hunoia.luno.action.definitions.ActionDefinitions
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.core.domain.TextIcon
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * 动作库条目的图标解析：调色板图标 > 自定义文字/表情 > 类型默认图标。
 *
 * 归在 `:feature:actions`：图标资源与调色板是动作模块的展示知识。
 * 返回值是「交给 UI 层解释的不透明模型」（[LunoIcon] / [TextIcon] / 应用图标 String），
 * 因此契约层不必引入 Compose 类型，搜索侧只需要原样透传；渲染方按类型分派
 * （`is LunoIcon -> icon.vector`，见 `SearchResultRows.iconOf` / `GridItemIcon`）。
 */
fun ActionLibraryEntry.resolvedIcon(): Any? {
    iconKey?.let { key ->
        IconPalette.byKey(key)?.let { return it }
        // 非 key 形态的（中文 / emoji / 带空格）是用户自定义文字；key 形态但查不到的是
        // 引用了已删除的 palette 条目 —— 回退类型默认图标，不再当文字渲染成首字。
        if (key.isNotBlank() && !IconPalette.looksLikeKey(key)) return TextIcon(key)
    }
    return ActionDefinitions.byTypeId(typeId)?.iconId?.let(LunoIcons::byId)
}
