package hunoia.luno.action.definitions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.RecentsPickerLayout
import hunoia.luno.action.model.actions.ActionMappingRegistry
import hunoia.luno.action.model.actions.enumValueOr
import hunoia.luno.action.model.actions.str
import hunoia.luno.core.domain.ACTION_PANEL_PARAM_PANEL_ID
import hunoia.luno.core.domain.ACTION_PANEL_TYPE_ID
import hunoia.luno.core.domain.Capability
import hunoia.luno.core.domain.GRID_PANEL_PARAM_PANEL_ID
import hunoia.luno.core.domain.GRID_PANEL_TYPE_ID
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.core.extension.ActionGroupSpec
import hunoia.luno.core.extension.ActionVariant
import hunoia.luno.core.extension.ParameterDefinition
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 应用内部动作：面板、显隐、入口与手势工具。 */
internal object InternalActionGroup : ActionGroup {

    override fun definitions(): List<ActionDefinition> = listOf(
        ActionDefinition(
            Action.NONE_TYPE_ID,
            "无",
            ActionCategory.NONE,
            Capability.None,
            iconId = LunoIcons.Block.id,
        ),
        ActionDefinition(
            "internal.subGesture",
            "子手势",
            ActionCategory.SUB_GESTURE,
            Capability.None,
            iconId = LunoIcons.Gesture.id,
        ),
        /**
         * 动作面板：触发时弹弧形菜单让用户挑一个。
         * 必须落到具名面板：选择页/动作库都不列它（在 `dynamicEntryTypeIds` 里），
         * 引用由「一行一个具名面板」的合成行带入，所以这里不靠 `required` 来挡——
         * 与 `internal.gridPanel` 保持同一套排除理由（两套理由只会让加新面板类型时漏一处）。
         */
        ActionDefinition(
            ACTION_PANEL_TYPE_ID,
            "动作面板",
            ActionCategory.PANEL,
            Capability.None,
            parameters = listOf(
                ParameterDefinition.Text(
                    key = ACTION_PANEL_PARAM_PANEL_ID,
                    label = "面板",
                    required = false,
                ),
            ),
            iconId = LunoIcons.RadioButtonChecked.id,
        ),
        /**
         * 网格面板：触发时在触点附近弹网格快捷中心。与 [ACTION_PANEL_TYPE_ID] 一样
         * 必须落到具体面板，但不带 panelId 参数：选择页按全局面板列表动态合成一行
         * 一个具名面板（见 `assembleDataTransform`），引用由合成行带进去；无参同时
         * 进不了动作库新建页（`ActionCatalog.libraryDefinitions` 只收有参动作），
         * 不必占 `libraryExcluded`。
         */
        ActionDefinition(
            GRID_PANEL_TYPE_ID,
            "面板",
            ActionCategory.PANEL,
            Capability.None,
            iconId = LunoIcons.GridView.id,
        ),
        /**
         * 打开 Luno 自身页面：唯一受控的自导航动作。
         *
         * 页面清单来自模块声明（`PageContributor`），这里只按 [hunoia.luno.core.extension.PageCatalog]
         * 展开成变体；不新增一页一个 typeId，也不在 Executor 里按 pageId 分支。
         */
        ActionDefinition(
            "internal.openPage",
            "打开页面",
            ActionCategory.NAVIGATION,
            Capability.None,
            iconId = LunoIcons.OpenInNew.id,
            group = ActionGroupSpec.Pages,
        ),
        // 显隐统一收进「设置 → 显隐」：显示/隐藏由场景规则覆盖。
        // 选择页只留两条临时隐藏：触钮版按时长（手势工具设置）、悬浮球版按界面级失效。
        ActionDefinition(
            "internal.hideTriggerButton",
            "临时隐藏触钮",
            ActionCategory.VISIBILITY,
            Capability.None,
            iconId = LunoIcons.VisibilityOff.id,
        ),
        ActionDefinition(
            "internal.hideFloatBall",
            "临时隐藏悬浮球",
            ActionCategory.VISIBILITY,
            Capability.None,
            iconId = LunoIcons.VisibilityOff.id,
        ),
        // 场景的胶囊输出：由显隐编辑页生成，不进选择页 / 动作库（见 dynamicEntryTypeIds）。
        // 参数在这里只为执行口做 Schema 声明；编辑入口在场景的「弹出胶囊」组。
        ActionDefinition(
            Action.ShowResultCapsule.TYPE_ID,
            "弹出结果胶囊",
            ActionCategory.VISIBILITY,
            Capability.None,
            parameters = listOf(
                ParameterDefinition.Text("text", "文案", required = false),
                ParameterDefinition.Text("clickAction", "点击动作", required = false, twoRow = true),
            ),
            iconId = LunoIcons.Lightbulb.id,
        ),
        ActionDefinition(
            "internal.quickSearch",
            "快速搜索",
            ActionCategory.GESTURE_TOOL,
            Capability.None,
            iconId = LunoIcons.Search.id,
        ),
        // 灵敏度在设置 tab 的「手势工具」页里配，动作本身无参。
        ActionDefinition(
            "internal.volumeScrub",
            "滑动调音量",
            ActionCategory.GESTURE_TOOL,
            Capability.None,
            iconId = LunoIcons.Widgets.id,
        ),
        ActionDefinition(
            "internal.pointer",
            "指针",
            ActionCategory.GESTURE_TOOL,
            Capability.None,
            iconId = LunoIcons.TouchApp.id,
        ),
        // 最近应用滚动选择器：横向/竖向拆成两条单动作，布局不再走行尾设置。
        ActionDefinition(
            "internal.recentsPicker",
            "最近应用",
            ActionCategory.GESTURE_TOOL,
            Capability.None,
            iconId = LunoIcons.FormatListBulleted.id,
            variants = listOf(
                ActionVariant("vertical", "最近应用（竖向）", mapOf("layout" to "VERTICAL")),
                ActionVariant("horizontal", "最近应用（横向）", mapOf("layout" to "HORIZONTAL")),
            ),
        ),
        // 无参定义：动作库只收有参动作，自动不显示；选择页仍可选。
        // 排除名单改为全局「最近应用黑名单」（动作设置），历史源头过滤。
        ActionDefinition(
            "internal.previousApp",
            "上一个应用",
            ActionCategory.APP,
            Capability.None,
            iconId = LunoIcons.SwapHoriz.id,
        ),
        // 识别剪贴板：读剪贴板，文本送分词视图、图片送 OCR 结果页（:service 进程内交接）。
        // 无参：选择页 / 触钮 / 子手势可选，动作库新建页不显示。
        ActionDefinition(
            "internal.clipboardRecognize",
            "识别剪贴板",
            ActionCategory.RECOGNITION,
            Capability.None,
            iconId = LunoIcons.DocumentScanner.id,
        ),
    )

    override fun installDecoders() {
        ActionMappingRegistry.register(Action.NONE_TYPE_ID) { Action.None }
        ActionMappingRegistry.register("internal.subGesture") { Action.SubGesture }
        ActionMappingRegistry.register("internal.hideTriggerButton") { Action.HideTriggerButton }
        ActionMappingRegistry.register("internal.hideFloatBall") { Action.HideFloatBall }
        ActionMappingRegistry.register(Action.ShowResultCapsule.TYPE_ID) { p ->
            Action.ShowResultCapsule(
                text = p.str("text"),
                clickAction = p.str("clickAction").takeIf { it.isNotBlank() }?.let { json ->
                    runCatching { JsonSerializer.decodeFromString<StoredAction>(json) }.getOrNull()
                },
            )
        }
        ActionMappingRegistry.register("internal.gridPanel") { p ->
            Action.GridPanel(p.str(GRID_PANEL_PARAM_PANEL_ID))
        }
        ActionMappingRegistry.register("internal.quickSearch") { Action.QuickSearch }
        ActionMappingRegistry.register("internal.volumeScrub") { p ->
            Action.VolumeScrub(
                // 未写阈值 = null，默认值由实现侧（配置层）决定，映射层不持默认。
                stepThresholdDp = (p["stepThresholdDp"] as? JsonPrimitive)
                    ?.contentOrNull?.toIntOrNull(),
            )
        }
        ActionMappingRegistry.register("internal.pointer") { Action.Pointer }
        ActionMappingRegistry.register("internal.recentsPicker") { p ->
            Action.RecentsPicker(
                layout = p.enumValueOr("layout", RecentsPickerLayout.VERTICAL),
                // 未写 = null，默认值由实现侧（配置层）决定，映射层不持默认。
                blankScrollSensitivityPercent =
                (p["sensitivityPercent"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull(),
                iconSizeDp = (p["iconSizeDp"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull(),
            )
        }
        ActionMappingRegistry.register("internal.openPage") { p -> Action.OpenPage(p.str("pageId")) }
        ActionMappingRegistry.register("internal.previousApp") { Action.PreviousApp }
        ActionMappingRegistry.register("internal.clipboardRecognize") { Action.ClipboardRecognize }
        // 动作面板由 SideGestureContainer.runGestureActions 就地展开成面板项，正常路径
        // 不会流到执行层。能走到这里说明面板被删或内容为空 —— 按「无动作」收口，
        // 而不是抛 UnknownActionTypeException 让手势链路报错。
        ActionMappingRegistry.register(ACTION_PANEL_TYPE_ID) { Action.None }
    }
}
