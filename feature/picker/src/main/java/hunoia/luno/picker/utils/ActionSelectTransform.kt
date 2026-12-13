package hunoia.luno.picker

import android.content.Context
import hunoia.luno.action.definitions.ActionDefinitions
import hunoia.luno.action.model.Action
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.actions.select.FloatBallSlot
import hunoia.luno.bridge.launcher.LauncherInfo
import hunoia.luno.config.model.ActionPanel
import hunoia.luno.config.model.GestureTriggerType
import hunoia.luno.config.model.GridPanel
import hunoia.luno.config.model.data.SubGesture
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.ACTION_PANEL_PARAM_PANEL_ID
import hunoia.luno.core.domain.ACTION_PANEL_TYPE_ID
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.core.domain.AppInfo
import hunoia.luno.core.domain.GRID_PANEL_PARAM_PANEL_ID
import hunoia.luno.core.domain.GRID_PANEL_TYPE_ID
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.actionPanelId
import hunoia.luno.core.domain.gridPanelId
import hunoia.luno.core.domain.launchQualifiedName
import hunoia.luno.core.domain.withLaunchMiniWindow
import hunoia.luno.core.extension.ActionCategory
import hunoia.luno.core.extension.ActionDefinition
import hunoia.luno.domain.action.ActionCatalog
import hunoia.luno.picker.R
import hunoia.luno.picker.UiState
import hunoia.luno.quickaccess.model.identity
import hunoia.luno.ui.component.actions.actionText
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 动作显示名：库引用 / 具名面板 / 子手势各自解析，其余走定义表。
 * 面板列表给默认空列表：调用方没配置上下文时面板行落回类型名。
 */
@Suppress("CyclomaticComplexMethod")
fun Context.actionTextWithSubGesture(
    action: StoredAction,
    subGestures: List<SubGesture>,
    actionLibraryEntries: List<ActionLibraryEntry>,
    actionPanels: List<ActionPanel> = emptyList(),
    gridPanels: List<GridPanel> = emptyList(),
    emptyIfNone: Boolean,
): String {
    if (action.typeId == "internal.libraryRef") {
        val id = (action.params["entryId"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        return actionLibraryEntries.firstOrNull { it.id == id }?.name
            ?: getString(hunoia.luno.actions.R.string.action_library_missing)
    }
    // 面板行显示具名面板而不是类型名；面板存在但没起名时给「未命名」，与设置页列表兜底一致。
    action.gridPanelId()?.let { panelId ->
        val panel = gridPanels.firstOrNull { it.id == panelId }
        if (panel != null) {
            return panel.name.ifBlank { getString(hunoia.luno.actions.R.string.grid_panel_unnamed) }
        }
    }
    action.actionPanelId()?.let { panelId ->
        val panel = actionPanels.firstOrNull { it.id == panelId }
        if (panel != null) {
            return panel.name.ifBlank { getString(hunoia.luno.actions.R.string.action_panel_unnamed) }
        }
    }
    if (action.typeId != "internal.subGesture") {
        return actionText(action, emptyIfNone = emptyIfNone)
    }
    val id = (action.params["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    return subGestures.firstOrNull { it.id == id }?.name
        ?: getString(R.string.action_sub_gesture)
}

internal fun actionCategory(action: StoredAction): ActionCategory = ActionDefinitions.byTypeId(action.typeId)?.category ?: ActionCategory.SYSTEM

internal fun createTitle(actionSelect: ActionSelect): String {
    val context = AppContext.get()
    if (actionSelect.copyDeepLink) {
        return context.getString(R.string.action_deep_links_pick_title)
    }
    when (actionSelect.floatBallSlot) {
        FloatBallSlot.TAP -> return context.getString(hunoia.luno.floatball.R.string.float_ball_tap_action)
        FloatBallSlot.LONG_PRESS -> return context.getString(hunoia.luno.floatball.R.string.float_ball_long_press_action)
        FloatBallSlot.DROP_CENTER -> return context.getString(hunoia.luno.floatball.R.string.float_ball_drop_action)
    }
    if (actionSelect.actionPanelId.isNotBlank()) {
        return if (actionSelect.actionPanelItemIndex >= 0) {
            context.getString(R.string.action_panel_item_long_press)
        } else {
            context.getString(hunoia.luno.actions.R.string.action_panel_add_item)
        }
    }
    if (actionSelect.gridPanelId.isNotBlank()) {
        // 面板项只进不出（想换动作就删了重加），进这页只会是加项。
        return context.getString(hunoia.luno.gridpanel.R.string.grid_panel_add_item)
    }
    if (actionSelect.visibilityProfileId.isNotBlank()) {
        return context.getString(
            if (actionSelect.visibilityEnter) {
                hunoia.luno.gesture.R.string.button_visibility_trigger_enter
            } else {
                hunoia.luno.gesture.R.string.button_visibility_trigger_exit
            },
        )
    }
    when (actionSelect.triggerType) {
        GestureTriggerType.Tap -> return context.getString(hunoia.luno.gesture.R.string.tap_action)
        GestureTriggerType.DoubleTap -> return context.getString(hunoia.luno.gesture.R.string.double_tap_action)
        GestureTriggerType.LongPress -> return context.getString(hunoia.luno.gesture.R.string.long_press)
        else -> Unit
    }
    val str1 = actionSelect.directionLabel.ifBlank { context.getString(R.string.action_select_slide) }
    val str2 = when (actionSelect.triggerType) {
        GestureTriggerType.Slide -> context.getString(R.string.short1)

        GestureTriggerType.SlideHold -> context.getString(hunoia.luno.gesture.R.string.slide_hold_action)

        GestureTriggerType.LongSlide -> context.getString(R.string.long1)

        GestureTriggerType.LongSlideHold -> context.getString(hunoia.luno.gesture.R.string.long_slide_hold_action)

        // 非滑动触发已在上面提前返回；这里只是让 when 在枚举扩项时保持穷尽。
        else -> actionSelect.directionLabel
    }
    return "$str1($str2)"
}

internal fun Any.toStoredAction(): StoredAction = when (this) {
    is StoredAction -> this

    is ActionLibraryEntry -> StoredAction.of("internal.libraryRef", "entryId" to id)

    is AppInfo -> hunoia.luno.core.domain.AppLaunchAction.stored(
        packageName = packageName,
        className = className,
        miniWindow = miniWindow,
        userId = userId,
    )

    is LauncherInfo.ShortcutInfo -> StoredAction.of(
        "app.launchShortcut",
        "data" to JsonSerializer.encodeToString(this),
    )

    else -> error("Unsupported selected action type: ${this::class.java.name}")
}

internal fun ActionDefinition.toStoredAction(): StoredAction = StoredAction(typeId)

internal fun assembleDataTransform(state: UiState): UiState {
    // excludedTypeIds 还没由 loadDataBody 填入时不要拼列表：空排除集会把
    // internal.none / 动态子手势等本应合成或排除的类型一起放进来，导致重复 key。
    if (state.excludedTypeIds.isEmpty()) return state
    val allActions = ActionCatalog.pickerDefinitions(state.excludedTypeIds)
        .map { def -> def.toStoredAction() }
        .toMutableList()
        .apply {
            // 面板项模式：挑的是「面板里放什么」。两种面板完全同一套行：
            // 1) 面板引用行（一行一个具名面板，排除自己）
            // 2) 子手势行（含已禁用的：禁用的仍可选、可引用，触发时提示「已禁用」）
            // 3) 「无」占位行（想留一个"什么都不做"的格子，而不是被迫放动作）
            // 小部件不走这里 —— 它不是动作，入口是顶部的「小部件」chip，不占列表行。
            if (state.isPanelItemMode) {
                val selfIds = setOfNotNull(
                    state.currentGridPanelId.takeIf { it.isNotBlank() },
                    state.currentActionPanelId.takeIf { it.isNotBlank() },
                )
                state.gridPanels
                    .filterNot { it.id in selfIds }
                    .forEach { panel ->
                        add(StoredAction.of(GRID_PANEL_TYPE_ID, GRID_PANEL_PARAM_PANEL_ID to panel.id))
                    }
                state.actionPanels
                    .filterNot { it.id in selfIds }
                    .forEach { panel ->
                        add(StoredAction.of(ACTION_PANEL_TYPE_ID, ACTION_PANEL_PARAM_PANEL_ID to panel.id))
                    }
                state.subGestures.forEach { gesture ->
                    add(StoredAction.of("internal.subGesture", "id" to gesture.id))
                }
                add(StoredAction.of(Action.NONE_TYPE_ID))
                return@apply
            }
            // 「无动作」置空入口：internal.none 被 libraryExcluded 滤掉（动作库不该建「无」），
            // 这里额外合成一行而不碰 pickerExcluded —— 空集合会让整张定义表变可选。
            // 复制 Deep Link 时不列：选「无」复制出指向 none 的链接没有意义。
            if (!state.copyDeepLink && none { it.typeId == Action.NONE_TYPE_ID }) {
                add(StoredAction.of(Action.NONE_TYPE_ID))
            }
            // 动作面板：一行一个具名面板，点哪行就把哪个 panelId 存进槽里。
            state.actionPanels.forEach { panel ->
                add(StoredAction.of(ACTION_PANEL_TYPE_ID, ACTION_PANEL_PARAM_PANEL_ID to panel.id))
            }
            // 网格面板：同上，一行一个具名网格面板。
            state.gridPanels.forEach { panel ->
                add(StoredAction.of(GRID_PANEL_TYPE_ID, GRID_PANEL_PARAM_PANEL_ID to panel.id))
            }
            // 子手势：不按启用过滤（禁用 = 可选可引用，只是触发时提示）；
            // 「不能引用自己」仍成立（子手势编辑器里排除当前 id）。
            state.subGestures
                .filter { gesture -> gesture.id != state.excludedSubGestureId }
                .forEach { gesture ->
                    add(StoredAction.of("internal.subGesture", "id" to gesture.id))
                }
        }
    val list1 = mutableListOf<StoredAction>()
    val list2 = mutableListOf<StoredAction>()
    allActions.forEach { action ->
        if (state.selectedRecord.isSelected(action)) list1.add(action) else list2.add(action)
    }
    val finalList = list1 + list2
    return state.copy(actions = finalList)
}

internal fun selectActionTransform(state: UiState, action: StoredAction): UiState = state.copy(selectedRecord = state.selectedRecord.selectAction(action))

/** 行尾设置弹窗确认：替换列表里的同型行；若它正是当前选中项，同步选中记录。 */
internal fun updateActionParamsTransform(state: UiState, old: StoredAction, new: StoredAction): UiState {
    val oldVariant = ActionDefinitions.byTypeId(old.typeId)?.variants?.firstOrNull { it.matches(old.params) }

    // 行尾设置打开的是选择页按变体表合成的行，它不一定已在 actions 里；
    // 按「同一变体」定位，找不到就追加，否则改完的参数会丢。
    fun sameRow(candidate: StoredAction): Boolean = candidate == old || (
        oldVariant != null && candidate.typeId == old.typeId &&
            ActionDefinitions.byTypeId(candidate.typeId)?.variants
                ?.firstOrNull { it.matches(candidate.params) }?.key == oldVariant.key
        )
    val index = state.actions.indexOfFirst(::sameRow)
    val actions = state.actions.toMutableList().apply {
        if (index >= 0) this[index] = new else add(new)
    }
    val current = state.selectedRecord.action
    return state.copy(
        actions = actions,
        selectedRecord = if (current != null && sameRow(current)) {
            state.selectedRecord.selectOne(new)
        } else {
            state.selectedRecord
        },
    )
}

internal fun selectAppInfoTransform(state: UiState, appInfo: AppInfo): UiState = state.copy(selectedRecord = state.selectedRecord.selectAppInfo(appInfo))

internal fun selectShortcutInfoTransform(state: UiState, shortcut: LauncherInfo.ShortcutInfo): UiState = state.copy(selectedRecord = state.selectedRecord.selectShortcutInfo(shortcut))

internal fun toggleMiniWindowTransform(state: UiState, appInfo: AppInfo, switchToMiniWindow: Boolean): UiState {
    val apps = state.apps.map { app ->
        if (app.identity == appInfo.identity) {
            app.copy(miniWindow = switchToMiniWindow)
        } else {
            app
        }
    }
    val current = state.selectedRecord.action
    val record = if (current?.launchQualifiedName() == appInfo.identity) {
        state.selectedRecord.selectOne(current.withLaunchMiniWindow(switchToMiniWindow))
    } else {
        state.selectedRecord
    }
    return state.copy(apps = apps, selectedRecord = record)
}
