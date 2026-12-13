package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.ui.icon.LunoIcons

/**
 * 应用冻结动作：一键冻结 / 解冻名单。
 *
 * 目标由「应用冻结」页维护的一键名单决定；解冻只作用于名单中当前 disabled 的包，
 * 不误伤系统里手动禁用的应用。执行器只调 capability:launch 的 PackageControl。
 */
internal object AppControlActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            "app.freezeOneKey",
            "冻结",
            ActionCategory.APP,
            Capability.Shizuku,
            iconId = LunoIcons.AcUnit.id,
        ),
        ActionDefinition(
            "app.unfreezeOneKey",
            "解冻",
            ActionCategory.APP,
            Capability.Shizuku,
            iconId = LunoIcons.LockOpen.id,
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register("app.freezeOneKey") { Action.FreezeOneKey }
        ActionMappingRegistry.register("app.unfreezeOneKey") { Action.UnfreezeOneKey }
    }
}
