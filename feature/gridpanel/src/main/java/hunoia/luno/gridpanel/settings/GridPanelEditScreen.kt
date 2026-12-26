package hunoia.luno.gridpanel.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.actions.library.IconPickerSheet
import hunoia.luno.config.model.GridPanel
import hunoia.luno.config.model.PanelKeyboardMode
import hunoia.luno.config.model.appearance.PanelAppearance
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.PanelDockCatalog
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.ui.PanelDockGlyph
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 网格面板属性编辑：名称 / 透明度 / 背景模糊 / 离屏边距。
 * 网格面板的项与列数在面板内管理；页数是派生值（编辑态滑到末尾虚页落项即建页）；
 * 列数只在编辑态双指调整；卡片宽高只在面板内的缩放手柄调整。
 * 装载必须显式 collect：拿到 DataStore 真实值前不能判「面板不存在」，首帧空配置会误报。
 */
@Composable
fun GridPanelEditScreen(
    panelId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current

    // 当前朝向：横屏打开改的是横屏设置，竖屏改竖屏，实时跟随旋转。
    fun isLandscape(): Boolean = configuration.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var loaded by remember { mutableStateOf(false) }
    var panel by remember(panelId) { mutableStateOf<GridPanel?>(null) }
    var globalAppearance by remember { mutableStateOf(PanelAppearance()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showIconPicker by remember { mutableStateOf(false) }
    LaunchedEffect(panelId) {
        TuneConfig.action.collect { settings ->
            panel = settings.actionGridPanels.panelById(panelId)
            globalAppearance = settings.panelAppearance
            loaded = true
        }
    }

    val current = panel
    if (current == null) {
        if (loaded) {
            LunoPage(
                title = stringResource(hunoia.luno.actions.R.string.grid_panel_unnamed),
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

    fun update(transform: (GridPanel) -> GridPanel) {
        scope.launch {
            TuneConfig.updateAction { settings ->
                val latest = settings.actionGridPanels.panelById(panelId) ?: return@updateAction settings
                settings.copy(actionGridPanels = settings.actionGridPanels.withPanel(transform(latest)))
            }
        }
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
                val latest = settings.actionGridPanels.panelById(panelId) ?: return@updateAction settings
                settings.copy(actionGridPanels = settings.actionGridPanels.withPanel(latest.copy(name = name)))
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
        title = current.name.ifBlank { stringResource(hunoia.luno.actions.R.string.grid_panel_unnamed) },
        onBack = { commitName(nameDraft, onBack) },
        actions = {
            // 删除从列表页移到编辑页右上角：带确认，删后返回。
            LunoIconButton(
                icon = LunoIcons.Delete,
                contentDescription = stringResource(hunoia.luno.design.R.string.delete),
                onClick = { showDeleteConfirm = true },
            )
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
                    current.name.ifBlank { stringResource(hunoia.luno.actions.R.string.grid_panel_unnamed) },
                )
                ConfirmDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    title = stringResource(R.string.grid_panel_delete_title),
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
                                settings.copy(actionGridPanels = settings.actionGridPanels.withoutPanel(panelId))
                            }
                            hunoia.luno.gridpanel.PanelResources.cleanup()
                            onBack()
                        }
                    },
                )
            }
        },
        sheets = {
            if (showIconPicker) {
                IconPickerSheet(
                    onDismissRequest = { showIconPicker = false },
                    currentKey = current.icon,
                    defaultIcon = LunoIcons.GridView,
                    onPick = { key ->
                        showIconPicker = false
                        update { it.copy(icon = key) }
                    },
                )
            }
        },
    ) {
        list(state = rememberLazyListState()) {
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
                item {
                    group {
                        row(
                            title = stringResource(R.string.grid_panel_icon),
                            subtitle = stringResource(R.string.grid_panel_icon_hint),
                            leading = {
                                PanelDockGlyph(
                                    icon = PanelDockCatalog.iconFor(current),
                                    size = RowIconSize,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            onClick = { showIconPicker = true },
                        )
                        switchRow(
                            title = stringResource(R.string.panel_keep_keyboard),
                            subtitle = stringResource(R.string.panel_keep_keyboard_hint),
                            checked = current.keyboardMode == PanelKeyboardMode.Keep,
                            onCheckedChange = { keep ->
                                update {
                                    it.copy(
                                        keyboardMode = if (keep) {
                                            PanelKeyboardMode.Keep
                                        } else {
                                            PanelKeyboardMode.Dismiss
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
                item {
                    val ownAppearance = current.appearance
                    PanelAppearanceControls(
                        appearance = ownAppearance,
                        global = globalAppearance,
                        landscape = isLandscape(),
                        onFollowGlobalChange = { follow ->
                            update { panel ->
                                panel.copy(
                                    appearance = if (follow) null else globalAppearance,
                                )
                            }
                        },
                        onCommit = { next -> update { it.copy(appearance = next) } },
                    )
                }
            }
        }
    }
}
