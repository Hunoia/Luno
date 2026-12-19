package hunoia.luno.gridpanel.settings.panel

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.config.model.ActionPanel
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.longPressVariant
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.DragReorderHandle
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.actions.actionTextCompose
import hunoia.luno.ui.component.dragReorderPlacement
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.rememberDragReorderState
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 单个动作面板编辑器：改名 + 面板项增删排序 + 逐项设长按变体。
 * 挑动作复用 `ActionSelect` 路由（`actionPanelId` 模式），分组/搜索/应用/快捷方式现成；
 * 落盘见 DataLoader.saveActionPanelItem。
 *
 * 排序是拖动手柄即时改本地草稿，松手才落盘；直接返回不丢已提交顺序。
 */
@Composable
fun ActionPanelEditScreen(
    panelId: String,
    onBack: () -> Unit,
    onPickItem: (ActionSelect) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 这里**不**用 collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())：
    // 兜底帧里 panelById 可能 miss（冷启动还没拿到真值），早先的实现在这里 early-return +
    // popBackStack，于是「点面板行 → 进编辑页 → 首帧判定面板不存在 → 立刻退回列表」，
    // 表现成点了完全没反应。现在显式收集，拿到 DataStore 真实值后才判断面板在不在。
    var loaded by remember { mutableStateOf(false) }
    var panel by remember(panelId) { mutableStateOf<ActionPanel?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // 拖动排序草稿由 DragReorderState 持有：null = 跟随配置，拖动手柄只改本地顺序，松手才落盘。
    fun persistItems(newItems: List<StoredAction>, cleanupResources: Boolean = false) {
        scope.launch {
            TuneConfig.updateAction { settings ->
                val latest = settings.actionPanels.panelById(panelId) ?: return@updateAction settings
                settings.copy(
                    actionPanels = settings.actionPanels.withPanel(latest.copy(items = newItems)),
                )
            }
            if (cleanupResources) hunoia.luno.gridpanel.PanelResources.cleanup()
        }
    }

    val reorder = rememberDragReorderState(
        panelId,
        current = { panel?.items.orEmpty() },
        onCommit = { persistItems(it) },
    )

    LaunchedEffect(panelId) {
        TuneConfig.action.collect { settings ->
            panel = settings.actionPanels.panelById(panelId)
            loaded = true
        }
    }
    val listState = rememberLazyListState()

    val current = panel
    if (current == null) {
        // 数据未到：本帧什么都不画（一次闪烁）。数据到了还不存在：给明确落点，不静默弹回。
        if (loaded) {
            LunoPage(
                title = stringResource(hunoia.luno.actions.R.string.action_panel_unnamed),
                onBack = onBack,
            ) {
                column {
                    block {
                        EmptyState(message = stringResource(hunoia.luno.gridpanel.R.string.action_panel_missing))
                    }
                }
            }
        }
        return
    }

    val items = reorder.items
    LaunchedEffect(current.items) {
        reorder.syncWithCurrent()
    }

    fun updateItems(newItems: List<StoredAction>, cleanupResources: Boolean = false) {
        reorder.draft = newItems
        persistItems(newItems, cleanupResources)
    }

    // 名称输入只改本地草稿，停止输入后一次性写盘，避免每键重写整份配置。
    var nameDraft by remember(panelId) { mutableStateOf(current.name) }
    LaunchedEffect(current.name) { nameDraft = current.name }
    fun commitName(name: String, onDone: () -> Unit = {}) {
        if (name == current.name) {
            onDone()
            return
        }
        scope.launch {
            TuneConfig.updateAction { settings ->
                val latest = settings.actionPanels.panelById(panelId) ?: return@updateAction settings
                settings.copy(actionPanels = settings.actionPanels.withPanel(latest.copy(name = name)))
            }
            onDone()
        }
    }
    LaunchedEffect(nameDraft) {
        if (nameDraft == current.name) return@LaunchedEffect
        delay(400L)
        commitName(nameDraft)
    }

    LunoPage(
        title = current.name.ifBlank { stringResource(hunoia.luno.actions.R.string.action_panel_unnamed) },
        onBack = { commitName(nameDraft, onBack) },
        actions = {
            // 删除从列表页移到编辑页右上角：带确认，删后返回。
            LunoIconButton(
                icon = LunoIcons.Delete,
                contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                onClick = { showDeleteConfirm = true },
            )
        },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { onPickItem(ActionSelect(actionPanelId = panelId)) },
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(hunoia.luno.actions.R.string.action_panel_add_item),
                )
            }
        },
        dialogs = {
            if (showDeleteConfirm) {
                // 引用数在弹窗打开时现查：引用可能刚在别的页面改过。
                var referenceCount by remember { mutableIntStateOf(0) }
                LaunchedEffect(showDeleteConfirm) {
                    if (showDeleteConfirm) referenceCount = TuneConfig.countPanelReferences(panelId)
                }
                val deleteDesc = stringResource(
                    R.string.action_panel_delete_desc,
                    current.name.ifBlank { stringResource(hunoia.luno.actions.R.string.action_panel_unnamed) },
                )
                ConfirmDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    title = stringResource(R.string.action_panel_delete_title),
                    text = if (referenceCount > 0) {
                        deleteDesc + "\n" + pluralStringResource(R.plurals.action_panel_delete_refs, referenceCount, referenceCount)
                    } else {
                        deleteDesc
                    },
                    destructive = true,
                    onConfirm = {
                        showDeleteConfirm = false
                        scope.launch {
                            TuneConfig.cleanPanelReferences(panelId)
                            TuneConfig.updateAction { settings ->
                                settings.copy(actionPanels = settings.actionPanels.withoutPanel(panelId))
                            }
                            hunoia.luno.gridpanel.PanelResources.cleanup()
                            onBack()
                        }
                    },
                )
            }
        },
    ) {
        list(state = listState) {
            lazy {
                item {
                    group(modifier = Modifier.padding(vertical = CardInnerSpacing)) {
                        inputRow(
                            label = stringResource(R.string.action_panel_name_hint),
                            value = nameDraft,
                            onValueChange = { nameDraft = it },
                        )
                    }
                }
                if (items.isEmpty()) {
                    // 空态按全站约定单独成卡：不再塞进「面板内容」组卡，否则组卡底 + 空态卡底
                    // 叠成两层。其他页面的空态也都是一张独立 EmptyState，组标题随空态一起隐藏。
                    item {
                        EmptyState(message = stringResource(R.string.action_panel_empty_hint))
                    }
                } else {
                    item {
                        group(title = stringResource(R.string.action_panel_items)) {
                            items.forEachIndexed { index, item ->
                                val variant = item.longPressVariant()
                                customRow { shape ->
                                    LunoSettingsRow(
                                        title = item.actionTextCompose(),
                                        subtitle = variant?.actionTextCompose()
                                            ?: stringResource(R.string.action_panel_item_no_long_press),
                                        modifier = Modifier.dragReorderPlacement(reorder, index),
                                        onClick = {
                                            onPickItem(
                                                ActionSelect(
                                                    actionPanelId = panelId,
                                                    actionPanelItemIndex = index,
                                                ),
                                            )
                                        },
                                        trailing = {
                                            Row {
                                                PressIconButton(
                                                    onClick = {
                                                        updateItems(
                                                            reorder.items.toMutableList()
                                                                .apply { removeAt(index) },
                                                            cleanupResources = true,
                                                        )
                                                    },
                                                ) {
                                                    Icon(
                                                        LunoIcons.Close.vector,
                                                        contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(RowIconSize),
                                                    )
                                                }
                                                // 拖动手柄放在删除右侧：按住只改本地顺序，松手落盘。
                                                DragReorderHandle(
                                                    reorder,
                                                    index,
                                                    stringResource(R.string.action_panel_item_drag),
                                                    panelId,
                                                    current.items,
                                                )
                                            }
                                        },
                                        shape = shape,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
