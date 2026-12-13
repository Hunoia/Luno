package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.action.model.actions.bool
import hunoia.luno.action.model.actions.str
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.core.extension.ParameterDefinition
import hunoia.luno.ui.icon.LunoIcons

/** 高级动作：shell 与「规则即动作」。 */
internal object AdvancedActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            "shell.custom",
            "自定义命令",
            ActionCategory.SYSTEM,
            Capability.Shizuku,
            listOf(
                ParameterDefinition.TextLarge("command", "Shell 命令"),
                ParameterDefinition.Bool("copyOutput", "复制输出到剪贴板", "false"),
                ParameterDefinition.Bool("insertOutput", "插入到输入框", "false"),
                ParameterDefinition.Bool("showToast", "显示结果", "false"),
            ),
            iconId = LunoIcons.Terminal.id,
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register("shell.custom") { p ->
            Action.CustomCommand(
                p.str("command"),
                p.bool("showToast"),
                p.bool("copyOutput"),
                p.bool("insertOutput"),
            )
        }
    }
}
