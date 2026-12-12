package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.ActionMappingRegistry
import hunoia.luno.action.model.str
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.domain.INPUT_TEXT_PARAM_SOURCE
import hunoia.luno.core.domain.InputTextSource
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 无障碍能力类动作。 */
internal object AccessibilityActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            "accessibility.back",
            "返回",
            ActionCategory.NAVIGATION,
            Capability.Accessibility,
            icon = LunoIcons.ArrowBack,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.home",
            "主页",
            ActionCategory.NAVIGATION,
            Capability.Accessibility,
            icon = LunoIcons.Home,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.recents",
            "最近任务",
            ActionCategory.NAVIGATION,
            Capability.Accessibility,
            icon = LunoIcons.ViewCarousel,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.tap",
            "点击",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.TouchApp,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.scrollForward",
            "向下滚动",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.VerticalAlignBottom,
            group = ActionGroupSpec.Scroll,
        ),
        ActionDefinition(
            "accessibility.scrollBackward",
            "向上滚动",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.VerticalAlignTop,
            group = ActionGroupSpec.Scroll,
        ),
        ActionDefinition(
            "accessibility.scrollToTop",
            "滑动到顶部",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.VerticalAlignTop,
            group = ActionGroupSpec.Scroll,
        ),
        ActionDefinition(
            "accessibility.scrollToBottom",
            "滑动到底部",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.VerticalAlignBottom,
            group = ActionGroupSpec.Scroll,
        ),
        ActionDefinition(
            "accessibility.screenshot",
            "截屏",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.Screenshot,
        ),
        ActionDefinition(
            "accessibility.screenPick",
            "识别屏幕内容",
            ActionCategory.RECOGNITION,
            Capability.Accessibility,
            icon = LunoIcons.DocumentScanner,
        ),
        ActionDefinition(
            Action.InputText.TYPE_ID,
            "输入文本",
            ActionCategory.TEXT,
            Capability.Accessibility,
            parameters = listOf(
                // 来源必填（默认固定文本）：选择页只放全可选动作，带必填参数的只能从动作库新建。
                ParameterDefinition.Choice(
                    key = INPUT_TEXT_PARAM_SOURCE,
                    label = "来源",
                    options = InputTextSource.entries.map { source ->
                        ParameterDefinition.Choice.Option(source.id, source.label())
                    },
                    required = true,
                    defaultValue = InputTextSource.TEXT.id,
                ),
                ParameterDefinition.TextLarge(
                    key = "text",
                    label = "文本内容",
                    required = true,
                    visibleWhen = { params ->
                        InputTextSource.fromId((params[INPUT_TEXT_PARAM_SOURCE] as? JsonPrimitive)?.contentOrNull) ==
                            InputTextSource.TEXT
                    },
                ),
            ),
            icon = LunoIcons.Keyboard,
        ),
        ActionDefinition(
            "accessibility.splitScreen",
            "分屏",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.Splitscreen,
        ),
        ActionDefinition(
            "accessibility.powerButton",
            "电源菜单",
            ActionCategory.SYSTEM,
            Capability.Accessibility,
            icon = LunoIcons.PowerSettingsNew,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.notificationPanel",
            "通知面板",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.Notifications,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.quickPanel",
            "快捷面板",
            ActionCategory.UI,
            Capability.Accessibility,
            icon = LunoIcons.Dashboard,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
        ActionDefinition(
            "accessibility.lockScreen",
            "锁屏",
            ActionCategory.SYSTEM,
            Capability.Accessibility,
            icon = LunoIcons.ScreenLockPortrait,
            alternativeCapabilities = setOf(Capability.Shizuku),
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register("accessibility.back") { Action.Back }
        ActionMappingRegistry.register("accessibility.home") { Action.Home }
        ActionMappingRegistry.register("accessibility.recents") { Action.Recents }
        ActionMappingRegistry.register("accessibility.tap") { Action.Tap }
        ActionMappingRegistry.register("accessibility.scrollForward") { Action.ScrollForward }
        ActionMappingRegistry.register("accessibility.scrollBackward") { Action.ScrollBackward }
        ActionMappingRegistry.register("accessibility.scrollToTop") { Action.ScrollToTop }
        ActionMappingRegistry.register("accessibility.scrollToBottom") { Action.ScrollToBottom }
        ActionMappingRegistry.register("accessibility.screenshot") { Action.Screenshot }
        ActionMappingRegistry.register("accessibility.screenPick") { Action.ScreenPick }
        ActionMappingRegistry.register(Action.InputText.TYPE_ID) { p ->
            Action.InputText(
                text = p.str("text"),
                source = InputTextSource.fromId(p.str(INPUT_TEXT_PARAM_SOURCE)),
            )
        }
        // 旧配置兼容：独立识链接页已并入识屏幽灵卡（长按含 URL 的文本时出现「打开链接」）。
        ActionMappingRegistry.register("accessibility.screenLinks") { Action.ScreenPick }
        ActionMappingRegistry.register("accessibility.splitScreen") { Action.SplitScreen }
        ActionMappingRegistry.register("accessibility.powerButton") { Action.PowerButton }
        ActionMappingRegistry.register("accessibility.notificationPanel") { Action.NotificationPanel }
        ActionMappingRegistry.register("accessibility.quickPanel") { Action.QuickPanel }
        ActionMappingRegistry.register("accessibility.lockScreen") { Action.LockScreen }
    }
}

/** 来源下拉的展示文案：枚举新增项时编译期就会提醒补文案。 */
private fun InputTextSource.label(): String = when (this) {
    InputTextSource.TEXT -> "固定文本"
    InputTextSource.CLIPBOARD -> "剪贴板"
    InputTextSource.TIME -> "当前时间"
    InputTextSource.DATE -> "当前日期"
    InputTextSource.DATETIME -> "日期时间"
}
