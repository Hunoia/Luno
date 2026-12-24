package hunoia.luno.action.model.actions

import hunoia.luno.core.common.LocalImageFiles
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.longPressVariant
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 快捷方式位图图标的落盘与清理。图标必须存文件（`iconPath` 会被序列化进动作），
 * 但不属于任何一轮配置写入——只有面板/动作真正删除时才该删，集中在此避免漏删。
 */
object ShortcutIconFiles {

    private const val SHORTCUT_TYPE = "app.launchShortcut"
    private const val ICON_DIR = "shortcut_icons"

    fun iconPathOf(action: StoredAction?): String? {
        if (action == null || action.typeId != SHORTCUT_TYPE) return null
        val data = (action.params["data"] as? JsonPrimitive)?.contentOrNull ?: return null
        return runCatching {
            kotlinx.serialization.json.Json.parseToJsonElement(data)
                .let { it as kotlinx.serialization.json.JsonObject }
                .get("iconPath")
                ?.let { element -> (element as? JsonPrimitive)?.contentOrNull }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /** 动作本体 + 长按变体里的图标路径（一个动作最多两份）。 */
    fun iconPathsOf(action: StoredAction?): List<String> {
        if (action == null) return emptyList()
        return listOfNotNull(
            iconPathOf(action),
            iconPathOf(action.longPressVariant()),
        )
    }

    fun delete(path: String?) = LocalImageFiles.delete(path)

    fun deleteFor(actions: Iterable<StoredAction>) {
        actions.forEach { action -> iconPathsOf(action).forEach(::delete) }
    }

    /** 清空整个图标目录（全量 reset 用）。 */
    fun deleteAll(context: android.content.Context) = LocalImageFiles.deleteAll(context, ICON_DIR)

    /**
     * 把动态快捷方式图标落成 PNG，返回绝对路径。
     *
     * 文件名由稳定 key 决定：同一入口重新导入时覆盖旧文件，不会在图标目录里留下副本。
     * 失败返回 null，调用方保留旧 `iconPath`。
     */
    fun saveBitmap(
        context: android.content.Context,
        bitmap: android.graphics.Bitmap?,
        key: String,
    ): String? = LocalImageFiles.saveBitmap(context, ICON_DIR, bitmap, key, stableName = true, maxKeyLength = 96)

    /** 只保留仍被引用的路径（恢复备份后清掉上一份配置遗留的孤儿文件）。 */
    fun deleteUnreferenced(context: android.content.Context, referenced: Set<String>) = LocalImageFiles.deleteUnreferenced(context, ICON_DIR, referenced)
}
