package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.action.model.actions.bool
import hunoia.luno.action.model.actions.queryParams
import hunoia.luno.action.model.actions.str
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.core.extension.ParameterDefinition
import hunoia.luno.ui.icon.LunoIcons

/** Intent / 分享类动作。 */
internal object IntentActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            "intent.openUrl",
            "打开链接",
            ActionCategory.TEXT,
            Capability.None,
            listOf(
                ParameterDefinition.Text("url", "URL"),
                ParameterDefinition.KeyValueMap("queryParameters", "Query 参数"),
                ParameterDefinition.Bool("miniWindow", "小窗打开", "false"),
            ),
            iconId = LunoIcons.OpenInNew.id,
        ),
        ActionDefinition(
            "intent.shareText",
            "分享剪贴板文本",
            ActionCategory.TEXT,
            Capability.None,
            iconId = LunoIcons.Share.id,
        ),
        ActionDefinition(
            "intent.shareFile",
            "分享文件",
            ActionCategory.TEXT,
            Capability.None,
            iconId = LunoIcons.Upload.id,
        ),
        ActionDefinition(
            "intent.assist",
            "系统助手",
            ActionCategory.SYSTEM,
            Capability.None,
            iconId = LunoIcons.Assistant.id,
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register("intent.openUrl") { p ->
            Action.OpenUrl(
                url = p.str("url"),
                queryParameters = p.queryParams(),
                miniWindow = p.bool("miniWindow"),
            )
        }
        ActionMappingRegistry.register("intent.shareText") { p ->
            // 搜索的「分享」打开方式会带 text 参数；选择页直接选时无参数，执行期读剪贴板。
            Action.ShareText(p.str("text"))
        }
        ActionMappingRegistry.register("intent.shareFile") { Action.ShareFile }
        ActionMappingRegistry.register("intent.assist") { Action.Assist }
    }
}
