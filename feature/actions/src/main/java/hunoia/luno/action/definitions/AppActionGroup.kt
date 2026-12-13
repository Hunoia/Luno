package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.action.model.actions.bool
import hunoia.luno.action.model.actions.mapOfStr
import hunoia.luno.action.model.actions.str
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.core.extension.ParameterDefinition
import hunoia.luno.ui.icon.LunoIcons

/** App 类动作：定义 + 解码映射同文件，新增应用动作只改这里。 */
internal object AppActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            hunoia.luno.core.domain.AppLaunchAction.TYPE_ID,
            "启动应用",
            ActionCategory.APP,
            Capability.None,
            listOf(
                ParameterDefinition.AppSelector("packageName", "应用", userIdKey = "userId"),
                ParameterDefinition.Bool("miniWindow", "小窗模式", "false"),
                ParameterDefinition.ActivitySelector("className", "Activity", required = false, packageKey = "packageName"),
                // Intent 覆盖：留空保持默认启动行为，与旧数据/旧交互完全一致。
                ParameterDefinition.Text(
                    "intentAction",
                    "Intent Action",
                    required = false,
                    placeholder = "如 android.intent.action.VIEW",
                    twoRow = true,
                ),
                ParameterDefinition.Text("data", "Data URI", required = false, twoRow = true),
                ParameterDefinition.KeyValueMap("extras", "Extras"),
            ),
            iconId = LunoIcons.Android.id,
        ),
        ActionDefinition(
            "app.details",
            "应用详情",
            ActionCategory.APP,
            Capability.None,
            listOf(ParameterDefinition.AppSelector("packageName", "应用", userIdKey = "userId")),
            iconId = LunoIcons.Info.id,
        ),
        // 无参定义：动作库自动不显示；小窗尺寸/位置一律用全局小窗设置。
        ActionDefinition(
            "app.popup",
            "小窗当前应用",
            ActionCategory.APP,
            Capability.None,
            iconId = LunoIcons.Window.id,
        ),
        // 独立动作：MIUI 原生迷你浮窗，位置/互换在「动作设置→小窗」的迷你小窗分组。
        ActionDefinition(
            "system.mini_window",
            "迷你小窗",
            ActionCategory.APP,
            Capability.Shizuku,
            iconId = LunoIcons.CropFree.id,
        ),
        ActionDefinition(
            "app.launchShortcut",
            "启动快捷方式",
            ActionCategory.APP,
            Capability.None,
            listOf(ParameterDefinition.Text("data", "快捷方式数据", required = false, twoRow = true)),
            iconId = LunoIcons.Shortcut.id,
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register(hunoia.luno.core.domain.AppLaunchAction.TYPE_ID) { p ->
            Action.LaunchApp(
                packageName = p.str("packageName"),
                miniWindow = p.bool("miniWindow"),
                className = p.str("className"),
                intentAction = p.str("intentAction"),
                data = p.str("data"),
                extras = p.mapOfStr("extras"),
                userId = p.str("userId").toIntOrNull() ?: 0,
            )
        }
        ActionMappingRegistry.register("app.details") { p ->
            Action.AppDetails(
                packageName = p.str("packageName"),
                userId = p.str("userId").toIntOrNull() ?: 0,
            )
        }
        ActionMappingRegistry.register("app.popup") { Action.Popup }
        ActionMappingRegistry.register("system.mini_window") { Action.MiniWindow }
        ActionMappingRegistry.register("app.launchShortcut") { p -> Action.LaunchShortcut(p.str("data")) }
    }
}
