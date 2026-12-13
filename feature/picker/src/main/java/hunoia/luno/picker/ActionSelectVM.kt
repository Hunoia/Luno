package hunoia.luno.picker

import androidx.lifecycle.viewModelScope
import com.aaron.compose.base.BaseComposeVM
import hunoia.luno.action.model.actions.ActionDeepLink
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.bridge.launcher.LauncherInfo
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.ActionLibraryEntry
import hunoia.luno.core.domain.AppInfo
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.runtime.Events
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.picker.R
import hunoia.luno.picker.SaveOutcome
import hunoia.luno.picker.updateActionParamsTransform
import hunoia.luno.quickaccess.model.qualifiedName
import hunoia.luno.quickaccess.query.catalog.SystemAppsVisibility
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ActionSelectVM(
    private val actionSelect: ActionSelect,
) : BaseComposeVM<UiState, UiEvent>() {

    override val initialState: UiState = UiState(
        title = createTitle(actionSelect),
    )

    init {
        loadData()
        observeSubGestures()
    }

    fun loadData() {
        viewModelScope.launch {
            loadDataBody(
                actionSelect = actionSelect,
                onUpdateState = { transform -> updateUiState(transform) },
            )
            assembleData()
        }
    }

    /**
     * `loadDataBody` 里的子手势是一次性快照，选择页开着时在主页改启用状态或名字不会更新。
     * 这里补响应式订阅；只在启用状态 + id + 名字变化时重算，避免重建整份动作列表。
     */
    private fun observeSubGestures() {
        viewModelScope.launch {
            GestureConfig.subGestures.collectLatest { settings ->
                val excludedId = uiState.excludedSubGestureId
                val visible = settings.subGestures
                    .filter { it.enabled && it.id != excludedId }
                    .map { it.id to it.name }
                val current = uiState.subGestures
                    .filter { it.enabled && it.id != excludedId }
                    .map { it.id to it.name }
                if (visible == current) return@collectLatest
                updateUiState { state -> state.copy(subGestures = settings.subGestures) }
                assembleData()
            }
        }
    }

    fun addNewShortcut(launcherInfo: LauncherInfo, shortcutInfo: LauncherInfo.ShortcutInfo) {
        updateUiState {
            val index = it.createShortcuts.indexOfFirst { info ->
                info.qualifiedName == launcherInfo.qualifiedName
            }
            if (index < 0) {
                return@updateUiState it
            }
            val newList = it.createShortcuts.toMutableList().apply {
                val cache = it.createShortcuts[index]
                set(index, cache.copy(shortcuts = cache.shortcuts + shortcutInfo))
            }
            it.copy(createShortcuts = newList)
        }
    }

    /** 行尾设置弹窗确认：写回列表参数；若该行正被选中，同步选中记录。 */
    fun updateActionParams(old: StoredAction, new: StoredAction) {
        updateUiState { state -> updateActionParamsTransform(state, old, new) }
    }

    /** 点一行 = 选中 + 立即落盘 + 返回：没有「再点一下取消」的中间态，也没有完成键可等。 */
    fun select(obj: Any) {
        // 只挑一个动作交回调用方（识别器输出）：不落盘、不写任何配置，发事件即收页。
        if (actionSelect.pickActionToken.isNotEmpty()) {
            Events.post(
                hunoia.luno.core.runtime.ActionPickedEvent(actionSelect.pickActionToken, obj.toStoredAction()),
            )
            finish()
            return
        }
        if (actionSelect.copyDeepLink) {
            val link = if (obj is ActionLibraryEntry) {
                ActionDeepLink.ofEntry(obj.id)
            } else {
                ActionDeepLink.ofAction(obj.toStoredAction())
            }
            val context = AppContext.get()
            ClipboardCenter.writeTextImmediate(link, context.getString(hunoia.luno.actions.R.string.action_deep_links))
            toast(R.string.action_deep_link_copied)
            // 只复制，不落盘：不能走 done()（= saveSettings），否则会空转写一次配置并多弹一条「保存成功」。
            finish()
            return
        }
        // 多选：只切换勾选，不落盘、不返回（右上角「提交」统一落盘）。
        if (uiState.selectedRecord.multiSelect) {
            updateUiState { it.copy(selectedRecord = it.selectedRecord.toggle(obj)) }
            return
        }
        when (obj) {
            is AppInfo -> updateUiState { selectAppInfoTransform(it, obj) }
            is LauncherInfo.ShortcutInfo -> updateUiState { selectShortcutInfoTransform(it, obj) }
            is StoredAction -> updateUiState { selectActionTransform(it, obj) }
            is ActionLibraryEntry -> updateUiState { selectActionTransform(it, obj.toStoredAction()) }
        }
        done()
    }

    /** 进入/退出多选：进出都清空已选，避免单选残留混进多选列表。 */
    fun toggleMultiSelect() {
        updateUiState { state ->
            val next = !state.selectedRecord.multiSelect
            state.copy(
                selectedRecord = state.selectedRecord.copy(multiSelect = next, list = emptyList()),
            )
        }
    }

    /** 清空多选已选（保持多选模式）。 */
    fun clearSelection() {
        updateUiState { state ->
            state.copy(selectedRecord = state.selectedRecord.copy(list = emptyList()))
        }
    }

    /** 多选确认：按调用方分派落盘；成功 / 缺面板收页，页满（网格）留在页面。 */
    fun confirmMultiSelect() {
        val items = uiState.selectedRecord.multiActions
        if (items.isEmpty()) {
            toast(R.string.action_select_none_selected)
            return
        }
        viewModelScope.launch {
            val outcome = if (actionSelect.actionPanelId.isNotBlank()) {
                saveActionPanelItems(actionSelect, items)
            } else {
                saveGridPanelItems(actionSelect, items)
            }
            when (outcome) {
                SaveOutcome.Saved -> toast(R.string.save_success)

                SaveOutcome.PageFull -> toast(R.string.grid_panel_page_full)

                SaveOutcome.TargetMissing -> toast(
                    if (actionSelect.actionPanelId.isNotBlank()) {
                        hunoia.luno.gridpanel.R.string.action_panel_missing
                    } else {
                        R.string.grid_panel_missing
                    },
                )
            }
            if (outcome != SaveOutcome.PageFull) finish()
        }
    }

    /**
     * 小部件选定 → 落盘 → 收页。绑定与配置在组合侧发起（要 Activity 回结果），这里只落盘。
     * 页满时不能报「保存成功」，否则用户看到的就是「添加没反应」；分别提示并回收 id。
     */
    fun commitWidget(provider: String, appWidgetId: Int, spanX: Int, spanY: Int) {
        finishWithGridResult {
            saveGridPanelWidget(
                actionSelect = actionSelect,
                provider = provider,
                appWidgetId = appWidgetId,
                spanX = spanX,
                spanY = spanY,
            )
        }
    }

    /** 内置小部件选定 → 落盘 → 收页（无宿主/授权流程，直接存条目）。[params] 见 architecture §9.2。 */
    fun commitInternalWidget(widgetId: String, params: String? = null) {
        finishWithGridResult {
            saveGridPanelInternalWidget(
                actionSelect = actionSelect,
                widgetId = widgetId,
                params = params,
            )
        }
    }

    /** 网格面板小部件落盘的统一收尾：页满/面板丢失不能报「保存成功」。 */
    private fun finishWithGridResult(save: suspend () -> GridPanelSaveResult) {
        var result: GridPanelSaveResult? = null
        viewModelScope.launch {
            result = save()
        }.invokeOnCompletion { error ->
            when {
                error == null && result == GridPanelSaveResult.Saved -> toast(R.string.save_success)
                error == null && result == GridPanelSaveResult.NoPanel -> toast(R.string.grid_panel_missing)
                else -> toast(R.string.save_failure)
            }
            finish()
        }
    }

    fun toggleMiniWindow(appInfo: AppInfo) {
        val switchToMiniWindow = !appInfo.miniWindow
        updateUiState { toggleMiniWindowTransform(it, appInfo, switchToMiniWindow) }
        if (switchToMiniWindow) {
            toast(R.string.enable_mini_window)
        } else {
            toast(R.string.disable_mini_window)
        }
    }

    fun done() {
        saveSettings()
    }

    fun updateShortcutInfos() {
        viewModelScope.launchWithLoading {
            updateShortcutInfosBody(
                getUiState = { uiState },
                updateUiState = { transform -> updateUiState(transform) },
                addNewShortcut = { launcherInfo, shortcutInfo -> addNewShortcut(launcherInfo, shortcutInfo) },
            )
        }
    }

    fun updateAppInfos(visibility: SystemAppsVisibility = SystemAppsVisibility()) {
        viewModelScope.launchWithLoading {
            updateAppInfosBody(
                getUiState = { uiState },
                updateUiState = { transform -> updateUiState(transform) },
                visibility = visibility,
            )
        }
    }

    /** 应用tab「系统应用两类开关」页内内存开关：更新本地态并重查，不落盘（默认关、不记忆）。 */
    fun setSystemVisibility(visibility: SystemAppsVisibility) {
        updateUiState { it.copy(systemVisibility = visibility) }
        updateAppInfos(visibility)
    }

    private fun assembleData() {
        updateUiState { assembleDataTransform(it) }
    }

    private fun saveSettings() {
        var outcome: SaveOutcome? = null
        viewModelScope.launch {
            outcome = saveSettingsAction(
                actionSelect = actionSelect,
                getUiState = { uiState },
                updateUiState = { transform -> updateUiState(transform) },
            )
        }.invokeOnCompletion {
            when {
                it != null -> toast(R.string.save_failure)

                outcome == SaveOutcome.PageFull -> toast(R.string.grid_panel_page_full)

                outcome == SaveOutcome.TargetMissing ->
                    if (actionSelect.gridPanelId.isNotBlank()) {
                        toast(R.string.grid_panel_missing)
                    } else {
                        toast(hunoia.luno.gridpanel.R.string.action_panel_missing)
                    }

                else -> toast(R.string.save_success)
            }
            if (it == null) finish()
        }
    }
}
