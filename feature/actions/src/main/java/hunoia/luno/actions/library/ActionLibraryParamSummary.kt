package hunoia.luno.actions.library

import android.content.Context
import hunoia.luno.action.definitions.ActionDefinitions
import hunoia.luno.action.definitions.ParameterDefinition
import hunoia.luno.actions.R
import hunoia.luno.core.domain.ActionLibraryEntry
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 动作库条目的副标题：已配置参数值；键值对只展键名，空值与 false 跳过。 */
fun actionLibraryParamSummary(entry: ActionLibraryEntry, context: Context): String {
    val definition = ActionDefinitions.byTypeId(entry.typeId)
    // 条件参数在当前取值下不显示（如非固定文本来源的「文本内容」），残留旧值也不进副标题。
    val hiddenKeys = definition?.parameters
        ?.filter { it.visibleWhen?.invoke(entry.params) == false }
        ?.mapTo(HashSet()) { it.key }
        .orEmpty()
    return entry.params.entries.mapNotNull { (key, value) ->
        if (key in hiddenKeys) return@mapNotNull null
        val text = when (value) {
            is JsonObject ->
                value.keys
                    .filter { it.isNotBlank() }
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(" · ")

            is JsonPrimitive -> value.contentOrNull?.takeIf(String::isNotBlank)

            else -> null
        }
        // 单选参数落盘的是稳定 id，副标题要显示选项文案（如「剪贴板」而不是「clipboard」）。
        val choiceLabel = text?.let { raw ->
            definition?.parameters
                ?.filterIsInstance<ParameterDefinition.Choice>()
                ?.firstOrNull { it.key == key }
                ?.labelOf(raw)
        }
        when {
            text == null -> null

            text == "false" -> null

            // userId 是内部参数：主用户不展示，分身显示可读标签。
            key == "userId" -> context.getString(R.string.app_clone_label)

            choiceLabel != null -> choiceLabel

            else -> text
        }
    }.joinToString(" · ")
}
