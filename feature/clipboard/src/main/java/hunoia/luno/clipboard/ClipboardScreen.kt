package hunoia.luno.clipboard

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.imageLoader
import dev.chrisbanes.haze.HazeState
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardMaxEntriesRange
import hunoia.luno.config.model.ClipboardMaxTextChars
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.ClipboardViewMode
import hunoia.luno.facade.ClipboardRecognitionSuggestion
import hunoia.luno.ui.component.FloatingBarLayout
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.LunoCapsuleSearch
import hunoia.luno.ui.component.LunoColumn
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.LunoMenuDivider
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.overlay.EdgeBarResolution
import hunoia.luno.ui.component.overlay.EdgeBarSlot
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.bindTopBarExpand
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.facade.LocalFacades
import hunoia.luno.ui.theme.ActionBarHeight
import hunoia.luno.ui.theme.BottomBarPadding
import hunoia.luno.ui.theme.BottomBarTabWidth
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockGutter
import hunoia.luno.ui.theme.DockMaxWidth
import hunoia.luno.ui.theme.DockTabHeight
import hunoia.luno.ui.theme.GridCellSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MediumShape
import hunoia.luno.ui.theme.MenuItemIconSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.MotionSwapIn
import hunoia.luno.ui.theme.NoSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.appHazeSource
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.glassCapsule
import kotlinx.coroutines.launch

/**
 * 剪贴板管理页：历史唯一来源 + 固定 / 删除 / 清空 / 搜索 / 批量 / 导入导出。
 *
 * 记录与捕获规则都在 `ClipboardCenter`：页面只消费流、发事件；进入页面补一次幂等
 * [ClipboardVM.refresh]（覆盖后台收不到系统回调的机型）。卡点按 = 写回剪贴板。
 *
 * 内容为双列瀑布流：文本卡按行数自适应高度、图片卡按宽高比，固定项置顶、不插分组标题；
 * 文本与图片合流，右上角菜单可切「显示模式：全部 / 仅文本 / 仅图片」（持久化到 [ClipboardSettings.viewMode]）。
 * 底栏常态是添加 / 搜索两个靠右的玻璃动作（ui-guidelines §4.2 动作底栏）；搜索点开展开为通栏双胶囊（§4.3）；选中态底栏保持 已选 N / 全选 / 固定 / 退出，删除在顶栏。记录设置（记录开关 /
 * 上限）收进右上角菜单打开的 sheet，数据菜单（导出 / 导入 / 清空全部）同处。
 */
@Composable
fun ClipboardScreen(
    onBack: () -> Unit,
    vm: ClipboardVM = viewModel(),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val facades = LocalFacades.current
    val context = LocalContext.current
    val gridState = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val dragState = remember { ClipboardDragState() }

    // 工具条文案（组合期取，配置变化会跟着重组）。
    val copyLabel = stringResource(R.string.clipboard_copy)
    val recognizeLabel = stringResource(R.string.clipboard_recognize)
    val searchLabel = stringResource(R.string.clipboard_search)
    val shareLabel = stringResource(R.string.clipboard_share)
    val floatLabel = stringResource(R.string.clipboard_float)
    val pinLabel = stringResource(R.string.clipboard_pin)
    val deleteLabel = stringResource(R.string.clipboard_delete)
    val moreLabel = stringResource(R.string.clipboard_more)
    val suggestionLabel = stringResource(R.string.clipboard_suggestion)

    fun buildSlots(
        entry: hunoia.luno.config.model.ClipboardEntry,
        suggestions: List<ClipboardRecognitionSuggestion>,
    ): Pair<List<EdgeBarSlot>, List<EdgeBarSlot>> {
        val ruleSlots = suggestions.take(2).map { item ->
            EdgeBarSlot(Icons.Default.AutoAwesome, item.label.ifBlank { suggestionLabel }, "rule:${item.ruleId}")
        }
        val actions = buildList {
            add(ClipboardToolAction.RECOGNIZE)
            add(ClipboardToolAction.COPY)
            if (entry.kind == hunoia.luno.config.model.ClipKind.TEXT) add(ClipboardToolAction.SEARCH)
            add(ClipboardToolAction.SHARE)
            add(ClipboardToolAction.FLOAT)
            add(ClipboardToolAction.PIN)
            add(ClipboardToolAction.DELETE)
        }
        val actionSlots = actions.map { action ->
            val label = when (action) {
                ClipboardToolAction.RECOGNIZE -> recognizeLabel
                ClipboardToolAction.COPY -> copyLabel
                ClipboardToolAction.SEARCH -> searchLabel
                ClipboardToolAction.SHARE -> shareLabel
                ClipboardToolAction.FLOAT -> floatLabel
                ClipboardToolAction.PIN -> pinLabel
                ClipboardToolAction.DELETE -> deleteLabel
            }
            EdgeBarSlot(action.icon, label, "action:${action.name}")
        }
        return splitClipboardSlots(
            ruleSlots + actionSlots,
            EdgeBarSlot(Icons.Default.MoreHoriz, moreLabel, "more"),
        )
    }

    fun runTool(id: String, entry: hunoia.luno.config.model.ClipboardEntry) {
        when {
            id == "more" -> Unit

            id.startsWith("rule:") -> {
                val ruleId = id.removePrefix("rule:")
                scope.launch {
                    runCatching { facades.clipboard.executeRecognitionSuggestion(context, entry.text, ruleId) }
                    dragState.end()
                }
            }

            id.startsWith("action:") -> {
                when (ClipboardToolAction.valueOf(id.removePrefix("action:"))) {
                    ClipboardToolAction.RECOGNIZE -> {
                        dragState.end()
                        if (entry.kind == hunoia.luno.config.model.ClipKind.TEXT) {
                            facades.clipboard.segmentText(context, entry.text)
                        } else {
                            val file = ClipboardCenter.imageFile(entry.imagePath.orEmpty())
                            if (file != null) {
                                scope.launch {
                                    facades.clipboard.ocrImage(
                                        context,
                                        android.net.Uri.fromFile(file),
                                        entry.mime ?: "image/*",
                                    )
                                }
                            }
                        }
                    }

                    ClipboardToolAction.COPY -> {
                        dragState.end()
                        vm.copy(entry)
                    }

                    ClipboardToolAction.SEARCH -> {
                        dragState.end()
                        facades.clipboard.searchText(context, entry.text)
                    }

                    ClipboardToolAction.SHARE -> {
                        dragState.end()
                        vm.share(context, entry)
                    }

                    ClipboardToolAction.FLOAT -> {
                        dragState.end()
                        facades.clipFloat.show(context, entry.id)
                    }

                    ClipboardToolAction.PIN -> {
                        dragState.end()
                        vm.togglePin(entry)
                    }

                    ClipboardToolAction.DELETE -> {
                        dragState.end()
                        vm.delete(entry)
                    }
                }
            }
        }
    }

    fun startDrag(
        entry: hunoia.luno.config.model.ClipboardEntry,
        window: Offset,
        screen: Offset,
    ) {
        val base = buildSlots(entry, emptyList())
        dragState.begin(entry, window, screen, base.first, base.second)
        if (entry.kind == hunoia.luno.config.model.ClipKind.TEXT && entry.text.isNotBlank()) {
            val id = entry.id
            scope.launch {
                val suggestions = runCatching { facades.clipboard.recognitionSuggestions(entry.text) }
                    .getOrDefault(emptyList())
                if (dragState.entry?.id == id) {
                    val slots = buildSlots(entry, suggestions)
                    dragState.updateSlots(slots.first, slots.second)
                }
            }
        }
    }

    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            val text = if (message.arg == null) {
                context.getString(message.resId)
            } else {
                context.getString(message.resId, message.arg)
            }
            showToast(text)
        }
    }

    // 查询 / 显示模式变化主动回顶（ui-guidelines §3.2 第 6 条）。
    LaunchedEffect(state.query, state.settings.viewMode) {
        gridState.scrollToItem(0)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { vm.export(context, it) } }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { vm.import(context, it) } }

    val visible = remember(state.entries, state.query, state.settings.viewMode) {
        clipboardVisibleEntries(state.entries, state.query, state.settings.viewMode)
    }
    val emptyMessage = when {
        state.entries.isEmpty() -> R.string.clipboard_empty
        state.query.isNotBlank() -> R.string.clipboard_empty_search
        state.settings.viewMode == ClipboardViewMode.TEXT -> R.string.clipboard_empty_text
        state.settings.viewMode == ClipboardViewMode.IMAGE -> R.string.clipboard_empty_image
        else -> R.string.clipboard_empty_search
    }

    LunoPage(
        title = stringResource(R.string.clipboard_title),
        onBack = onBack,
        bottomBarInitialHeight = ActionBarHeight + BottomBarPadding,
        actions = {
            // 常态：选择入口 + 数据 / 设置菜单；选中态：删除（退出左侧）+ 退出，菜单隐藏。
            if (state.selectionMode) {
                PressIconButton(
                    onClick = { vm.deleteSelected() },
                    enabled = state.selectedIds.isNotEmpty(),
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.clipboard_delete_selected),
                    )
                }
                PressIconButton(onClick = { vm.toggleSelectionMode() }) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.clipboard_clear_selection),
                    )
                }
            } else {
                PressIconButton(
                    onClick = { vm.toggleSelectionMode() },
                    enabled = visible.isNotEmpty(),
                ) {
                    Icon(
                        Icons.Default.Checklist,
                        contentDescription = stringResource(R.string.clipboard_select),
                    )
                }
                ClipboardTopMenu(
                    viewMode = state.settings.viewMode,
                    onCycleViewMode = { vm.cycleViewMode() },
                    onSettings = { vm.openSettingsSheet() },
                    onExport = { exportLauncher.launch("luno_clipboard.json") },
                    onImport = { importLauncher.launch("application/json") },
                    onClearAll = { vm.requestClear() },
                    // 导出只含文本（图片不进导出）；清空按全部类型算，隐藏图片时也照样能清。
                    exportEnabled = state.entries.any { it.kind == ClipKind.TEXT && it.text.isNotBlank() },
                    clearEnabled = state.entries.isNotEmpty(),
                )
            }
        },
        bottomBar = { hazeState ->
            // 只包一层「撑满宽、贴底」的容器（见 LunoPage 底栏高度契约），不要 fillMaxSize。
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                ClipboardToolbar(
                    hazeState = hazeState,
                    selectionMode = state.selectionMode,
                    selectedCount = state.selectedIds.size,
                    query = state.query,
                    searchExpanded = state.searchExpanded,
                    onQueryChange = { vm.setQuery(it) },
                    onToggleSearch = { vm.toggleSearch() },
                    onAdd = { vm.openAddDialog() },
                    onSelectAll = { vm.selectAll(visible.map { it.id }) },
                    onPinSelected = { vm.pinSelected() },
                    onExitSelection = { vm.toggleSelectionMode() },
                )
            }
        },
        sheets = {
            if (state.settingsSheet) {
                ClipboardSettingsSheet(
                    settings = state.settings,
                    onRecordEnabledChange = { vm.setRecordEnabled(it) },
                    onMaxEntriesChange = { vm.setMaxEntries(it) },
                    onDismiss = { vm.dismissSettingsSheet() },
                )
            }
        },
        dialogs = {
            if (state.addDialog) {
                val tooLong = stringResource(R.string.clipboard_add_too_long)
                TextInputDialog(
                    title = stringResource(R.string.clipboard_add_text),
                    label = stringResource(R.string.clipboard_add_text_label),
                    initialValue = "",
                    onDismissRequest = { vm.dismissAddDialog() },
                    onConfirm = { vm.addText(it) },
                    singleLine = false,
                    minLines = 3,
                    requireNonBlank = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    validator = { text ->
                        if (text.trim().toByteArray(Charsets.UTF_8).size > ClipboardMaxTextChars) tooLong else null
                    },
                )
            }
            if (state.clearConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.clipboard_clear_confirm_title),
                    text = stringResource(R.string.clipboard_clear_confirm_desc),
                    destructive = true,
                    onDismissRequest = { vm.dismissClear() },
                    onConfirm = { vm.confirmClear() },
                )
            }
        },
        floatingContent = { _ ->
            if (dragState.active) {
                ClipboardDragLayer(state = dragState)
            }
        },
    ) {
        raw { env ->
            env.bindTopBarExpand(gridState)
            val hazeState = env.hazeState
            val scrollConnection = env.nestedScrollConnection
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .then(
                        if (hazeState != null) Modifier.appHazeSource(hazeState) else Modifier,
                    )
                    .then(
                        if (scrollConnection != null) {
                            Modifier.nestedScroll(scrollConnection)
                        } else {
                            Modifier
                        },
                    ),
                contentPadding = PaddingValues(
                    start = PageGutter,
                    end = PageGutter,
                    top = env.topPadding,
                    bottom = env.bottomPadding + ContentBottom,
                ),
                // 双列瀑布流的行列间距用网格 cell 的 4dp（比列表 16dp 紧凑一档）。
                verticalItemSpacing = GridCellSpacing,
                horizontalArrangement = Arrangement.spacedBy(GridCellSpacing),
            ) {
                if (visible.isEmpty()) {
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                        EmptyState(message = stringResource(emptyMessage))
                    }
                } else {
                    // 固定项由 `clipboardVisibleEntries` 置顶；卡高随内容 / 图片比例，列间错落。
                    items(visible, key = { it.id }) { entry ->
                        Box(Modifier.fillMaxWidth().animateItem()) {
                            ClipboardCard(
                                entry = entry,
                                selectionMode = state.selectionMode,
                                selected = entry.id in state.selectedIds,
                                onClick = { vm.onEntryClick(entry) },
                                onTogglePin = { vm.togglePin(entry) },
                                onDelete = { vm.delete(entry) },
                                onShare = { vm.share(context, entry) },
                                onFloat = { facades.clipFloat.show(context, entry.id) },
                                onDragStart = { window, screen -> startDrag(entry, window, screen) },
                                onDrag = { window, screen -> dragState.move(window, screen) },
                                onDragEnd = { screen ->
                                    when (val result = dragState.resolve(screen)) {
                                        is EdgeBarResolution.Bar ->
                                            dragState.visibleSlots.getOrNull(result.index)?.id
                                                ?.let { runTool(it, entry) }

                                        is EdgeBarResolution.Overflow ->
                                            dragState.overflowSlots.getOrNull(result.index)?.id
                                                ?.let { runTool(it, entry) }

                                        // 只收起：停在「更多」上（停留不足）/ 面板开着落在面板外。
                                        EdgeBarResolution.Dismissed,
                                        EdgeBarResolution.None,
                                        -> dragState.end()
                                    }
                                },
                                onDragCancel = { dragState.end() },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 卡上浮层（固定徽标 / 菜单 / 勾选）的底片透明度：保证压在图片上也读得清。 */
private const val CardOverlayScrimAlpha = 0.78f

/** 卡内文本上限：瀑布流里再长也没有意义，超过即省略（点按复制仍是全文）。 */
private const val CardTextMaxLines = 8

/** 图片卡高度按宽高比推，夹在此范围：下限兼作命中区，上限避免超长图把一列拉得过长。 */
private val CardImageMinHeight = 48.dp
private val CardImageMaxHeight = 220.dp

/** 顶部「数据 / 设置」下拉菜单：记录设置、显示模式（全部 / 仅文本 / 仅图片）、导出 / 导入、清空全部。 */
@Composable
private fun ClipboardTopMenu(
    viewMode: ClipboardViewMode,
    onCycleViewMode: () -> Unit,
    onSettings: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onClearAll: () -> Unit,
    exportEnabled: Boolean,
    clearEnabled: Boolean,
) {
    val menuState = rememberLunoMenuState()
    Box {
        LunoMenuButton(state = menuState) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
            )
        }
        LunoDropdownMenu(state = menuState) {
            LunoDropdownMenuItem(
                text = stringResource(R.string.clipboard_settings_group),
                onClick = onSettings,
            )
            LunoDropdownMenuItem(
                text = stringResource(
                    R.string.clipboard_view_mode,
                    stringResource(
                        when (viewMode) {
                            ClipboardViewMode.ALL -> R.string.clipboard_view_all
                            ClipboardViewMode.TEXT -> R.string.clipboard_view_text
                            ClipboardViewMode.IMAGE -> R.string.clipboard_view_image
                        },
                    ),
                ),
                onClick = onCycleViewMode,
                // 单条循环项：点一下切到下一态，菜单保持打开。
                keepsOpen = true,
            )
            // 记录设置 / 显示模式 与 导入导出 / 破坏性操作 分成两组。
            LunoMenuDivider()
            LunoDropdownMenuItem(
                text = stringResource(R.string.clipboard_export),
                onClick = onExport,
                enabled = exportEnabled,
            )
            LunoDropdownMenuItem(
                text = stringResource(R.string.clipboard_import),
                onClick = onImport,
            )
            LunoDropdownMenuItem(
                text = stringResource(R.string.clipboard_clear_all),
                onClick = onClearAll,
                enabled = clearEnabled,
                isError = true,
            )
        }
    }
}

/**
 * 底部工具条（ui-guidelines §4.2 / §4.3）。
 *
 * - 常态：靠右玻璃动作胶囊，添加（左）+ 搜索（右）两个动作；
 * - 搜索态：通栏双玻璃胶囊（`LunoCapsuleSearch`），与常态叠层 alpha 互换；
 * - 选中态：居中玻璃胶囊（已选 N / 全选 / 固定 / 退出），几何保持原样。
 *
 * IME 与安全区处理同原实现：键盘 / 导航取并集、先收键盘再清 query、返回键先收搜索框、
 * 输入框节点保留到键盘滑完再移除、`swallowTouches` 防穿透。
 */
@Composable
private fun ClipboardToolbar(
    hazeState: HazeState,
    selectionMode: Boolean,
    selectedCount: Int,
    query: String,
    searchExpanded: Boolean,
    onQueryChange: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onAdd: () -> Unit,
    onSelectAll: () -> Unit,
    onPinSelected: () -> Unit,
    onExitSelection: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(density, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }

    // 收起：hide 键盘 + 清 query + 关搜索态**立即**；输入框节点保留到键盘滑完（imeVisible=false）
    // 才移除，焦点 / InputConnection 不断 → 键盘有完整下滑动画（FlClash 同款）。
    fun closeSearch() {
        keyboard?.hide()
        onQueryChange("")
        onToggleSearch()
    }
    // 系统返回先收搜索框，否则输入到一半直接退页。
    BackHandler(enabled = searchExpanded) { closeSearch() }

    // 键盘与导航栏取并集：IME 可见时底部 inset 已含导航栏，相加会多顶一截。
    val bottomInsets = WindowInsets.navigationBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    val searchAlpha by animateFloatAsState(
        targetValue = if (searchExpanded) 1f else 0f,
        animationSpec = tween(MotionSwapIn),
        label = "clipboardSearchAlpha",
    )

    Box(Modifier.fillMaxWidth()) {
        if (!searchExpanded) {
            if (selectionMode) {
                SelectionBar(
                    hazeState = hazeState,
                    selectedCount = selectedCount,
                    onSelectAll = onSelectAll,
                    onPin = onPinSelected,
                    onExitSelection = onExitSelection,
                )
            } else {
                // 靠右动作底栏：添加（左）+ 搜索（右）；alpha 与搜索层交叉淡出。
                LunoActionBar(
                    hazeState = hazeState,
                    modifier = Modifier.graphicsLayer { alpha = 1f - searchAlpha },
                ) {
                    LunoActionBarItem(
                        onClick = onAdd,
                        icon = Icons.Default.Add,
                        contentDescription = stringResource(R.string.clipboard_add_text),
                    )
                    LunoActionBarItem(
                        onClick = { onToggleSearch() },
                        icon = Icons.Default.Search,
                        contentDescription = stringResource(R.string.clipboard_search_hint),
                    )
                }
            }
        }
        // 搜索层：叠在上层，alpha 立即淡出/淡入；节点保留到键盘滑完再移除。
        if (searchExpanded || imeVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .swallowTouches()
                    .windowInsetsPadding(bottomInsets)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(start = PageGutter, end = PageGutter, bottom = BottomBarPadding)
                    .graphicsLayer { alpha = searchAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LunoCapsuleSearch(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.clipboard_search_hint),
                    onCancel = { closeSearch() },
                    cancelContentDescription = stringResource(R.string.clipboard_search_collapse),
                    hazeState = hazeState,
                    focusRequester = focusRequester,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DockMaxWidth)
                        .height(DockCapsuleHeight),
                )
            }
        }
    }
}

/**
 * 选中态底栏（保持原样）：居中玻璃胶囊，已选数量 + 全选 / 固定 + 尾槽退出。
 * 几何仍按三段 chip 的总宽算，切换选中态时胶囊宽不变。
 */
@Composable
private fun SelectionBar(
    hazeState: HazeState,
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onPin: () -> Unit,
    onExitSelection: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .swallowTouches()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .only(WindowInsetsSides.Bottom)
                    .union(WindowInsets.ime.only(WindowInsetsSides.Bottom)),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = DockGutter, end = DockGutter, bottom = BottomBarPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // 沿用原 chip 底栏的总宽（3 槽 + 尾槽），选中态胶囊宽与常态不跳。
            val dockWidth = FloatingBarLayout.barWidth(maxWidth)
            val rawChipWidth = (dockWidth - DockTabHeight - TileInnerPadding * 2) / SelectionChipCount
            // 极窄屏连 48dp 下限都放不下时按可用宽压缩，宁可窄一点也不让胶囊溢出。
            val chipWidth = min(
                FloatingBarLayout.tabWidth(
                    barWidth = dockWidth,
                    tabCount = SelectionChipCount,
                    maxTabWidth = BottomBarTabWidth,
                    innerPadding = TileInnerPadding,
                    reservedWidth = DockTabHeight,
                ),
                rawChipWidth,
            )
            val capsuleWidth = FloatingBarLayout.capsuleWidth(
                tabWidth = chipWidth,
                tabCount = SelectionChipCount,
                innerPadding = TileInnerPadding,
                trailingSlot = DockTabHeight,
            )
            Row(
                modifier = Modifier
                    .width(capsuleWidth)
                    .height(DockTabHeight + TileInnerPadding * 2)
                    .glassCapsule(hazeState),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolbarSelectionContent(
                    selectedCount = selectedCount,
                    onSelectAll = onSelectAll,
                    onPin = onPin,
                    modifier = Modifier.weight(1f).height(DockTabHeight),
                )
                SlotButton(
                    onClick = onExitSelection,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.clipboard_clear_selection),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 选中态胶囊宽沿用的槽位数（原底栏文本 / 图片 / 设置三段）。 */
private const val SelectionChipCount = 3

/**
 * 尾槽单颗图标按钮：自己画点击区（不用 IconButton——其固定 48dp 与尾槽见方不对齐），
 * 点在死区上不穿透（整条底栏已 swallowTouches）。
 */
@Composable
private fun SlotButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Box(
        modifier = Modifier
            .size(DockTabHeight)
            .clip(CircleShape)
            .pressClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
        )
    }
}

/** 选中态：已选数量 + 全选 / 固定（删除在顶栏、退出在尾槽）。 */
@Composable
private fun ToolbarSelectionContent(
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = selectedCount.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            // 与 AppControl 选中数一致：左边距对齐按钮图标内缩（IconButton 40dp / 24dp → 8dp）。
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        PressIconButton(onClick = onSelectAll) {
            Icon(
                Icons.Default.SelectAll,
                contentDescription = stringResource(R.string.clipboard_select_all),
            )
        }
        PressIconButton(onClick = onPin) {
            Icon(
                Icons.Default.PushPin,
                contentDescription = stringResource(R.string.clipboard_pin_selected),
            )
        }
    }
}

/**
 * 只吃事件、不做任何事：把落在工具条矩形范围内的触摸从下层网格手里拿回来。
 * 工具条悬浮在内容之上（`bottomBar`），没挂 pointerInput 的空白区域会穿透到卡片。
 */
private fun Modifier.swallowTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
        }
    }
}

/** 记录设置 sheet：记录开关 + 未固定条目上限（原「设置」分段的内容）。 */
@Composable
private fun ClipboardSettingsSheet(
    settings: ClipboardSettings,
    onRecordEnabledChange: (Boolean) -> Unit,
    onMaxEntriesChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.clipboard_settings_group),
    ) {
        LunoColumn(
            contentPadding = NoSpacing,
            topPadding = SheetContentTopPadding,
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            group {
                switchRow(
                    title = stringResource(R.string.clipboard_record_enabled),
                    subtitle = stringResource(R.string.clipboard_record_enabled_hint),
                    checked = settings.recordEnabled,
                    onCheckedChange = onRecordEnabledChange,
                )
                row(
                    title = stringResource(R.string.clipboard_max_entries),
                    trailing = {
                        MaxEntriesControls(
                            value = settings.maxEntries,
                            onValueChange = onMaxEntriesChange,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 双列瀑布流里的一张卡：文本卡按行数自适应、图片卡按宽高比；固定徽标左上，
 * ⋮ 菜单 / 选中勾选右上，点按复制。
 */
@Composable
private fun ClipboardCard(
    entry: ClipboardEntry,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onFloat: () -> Unit,
    onDragStart: (window: Offset, screen: Offset) -> Unit,
    onDrag: (window: Offset, screen: Offset) -> Unit,
    onDragEnd: (screen: Offset) -> Unit,
    onDragCancel: () -> Unit,
) {
    if (entry.kind == ClipKind.IMAGE) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val ratio = remember(entry.imagePath) { imageAspectRatio(entry.imagePath) }
            val height = if (ratio == null) {
                maxWidth
            } else {
                (maxWidth / ratio).coerceIn(CardImageMinHeight, CardImageMaxHeight)
            }
            CardShell(
                entry = entry,
                height = height,
                selectionMode = selectionMode,
                selected = selected,
                onClick = onClick,
                onTogglePin = onTogglePin,
                onDelete = onDelete,
                onShare = onShare,
                onFloat = onFloat,
                onDragStart = onDragStart,
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel,
            )
        }
    } else {
        CardShell(
            entry = entry,
            height = null,
            selectionMode = selectionMode,
            selected = selected,
            onClick = onClick,
            onTogglePin = onTogglePin,
            onDelete = onDelete,
            onShare = onShare,
            onFloat = onFloat,
            onDragStart = onDragStart,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
            onDragCancel = onDragCancel,
        )
    }
}

@Composable
private fun CardShell(
    entry: ClipboardEntry,
    height: Dp?,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onFloat: () -> Unit,
    onDragStart: (window: Offset, screen: Offset) -> Unit,
    onDrag: (window: Offset, screen: Offset) -> Unit,
    onDragEnd: (screen: Offset) -> Unit,
    onDragCancel: () -> Unit,
) {
    val context = LocalContext.current
    val copyLabel = stringResource(R.string.clipboard_copy)
    val imageLabel = stringResource(R.string.clipboard_image)
    val pinnedLabel = stringResource(R.string.clipboard_pinned_badge)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastScreen by remember { mutableStateOf(Offset.Zero) }
    val background = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        cardSurfaceColor()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (height != null) Modifier.height(height) else Modifier.heightIn(min = MinInteractiveSize))
            .clip(MediumShape)
            .background(background)
            .onGloballyPositioned { coords = it },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (height != null) Modifier.fillMaxSize() else Modifier)
                .then(
                    if (selectionMode) {
                        Modifier
                    } else {
                        Modifier.pointerInput(entry.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { local ->
                                    val window = coords?.localToWindow(local) ?: local
                                    val screen = coords?.localToScreen(local) ?: local
                                    lastScreen = screen
                                    onDragStart(window, screen)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val window = coords?.localToWindow(change.position) ?: change.position
                                    val screen = coords?.localToScreen(change.position) ?: change.position
                                    lastScreen = screen
                                    onDrag(window, screen)
                                },
                                onDragEnd = { onDragEnd(lastScreen) },
                                onDragCancel = { onDragCancel() },
                            )
                        }
                    },
                )
                .pressClickable(
                    role = if (selectionMode) Role.Checkbox else Role.Button,
                    onClickLabel = if (selectionMode) null else copyLabel,
                    onClick = onClick,
                )
                .semantics {
                    if (entry.kind == ClipKind.IMAGE) contentDescription = imageLabel
                    if (entry.pinned) stateDescription = pinnedLabel
                    if (selectionMode) this.selected = selected
                },
        ) {
            when (entry.kind) {
                ClipKind.TEXT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 右留白让出右上角的菜单 / 勾选浮层；有固定徽标时首行整体下移一格。
                            .padding(
                                start = CardInnerSpacing,
                                end = SubMinInteractiveSize + GridCellSpacing,
                                top = if (entry.pinned) RowIconSize + GridCellSpacing else CardInnerSpacing,
                                bottom = CardInnerSpacing,
                            ),
                    ) {
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = CardTextMaxLines,
                            minLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val time = ClipboardVM.formatTime(entry.time)
                        if (time.isNotEmpty()) {
                            Text(
                                text = time,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = GridCellSpacing),
                            )
                        }
                    }
                }

                ClipKind.IMAGE -> {
                    var imageFailed by remember(entry.imagePath) { mutableStateOf(false) }
                    val file = remember(entry.imagePath) { ClipboardCenter.imageFile(entry.imagePath) }
                    if (file != null && !imageFailed) {
                        AsyncImage(
                            model = file,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            imageLoader = context.imageLoader,
                            onError = { imageFailed = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (entry.pinned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(GridCellSpacing)
                    .size(RowIconSize)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = CardOverlayScrimAlpha),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = pinnedLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(MenuItemIconSize),
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(GridCellSpacing)
                .size(SubMinInteractiveSize)
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = CardOverlayScrimAlpha),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = null,
                    modifier = Modifier.size(RowIconSize),
                )
            } else {
                val rowMenu = rememberLunoMenuState()
                LunoMenuButton(state = rowMenu, modifier = Modifier.size(SubMinInteractiveSize)) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                        modifier = Modifier.size(MenuItemIconSize),
                    )
                }
                LunoDropdownMenu(state = rowMenu) {
                    LunoDropdownMenuItem(
                        text = stringResource(
                            if (entry.pinned) R.string.clipboard_unpin else R.string.clipboard_pin,
                        ),
                        onClick = onTogglePin,
                    )
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.clipboard_share),
                        onClick = onShare,
                    )
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.clipboard_float),
                        onClick = onFloat,
                    )
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.clipboard_delete),
                        onClick = onDelete,
                        isError = true,
                    )
                }
            }
        }
    }
}

/** 图片宽高比：只读文件头（不解码像素），读不到 / 异常时返回 null（卡按方形兜底）。 */
private fun imageAspectRatio(path: String?): Float? = path
    ?.let { ClipboardCenter.imageFile(it) }
    ?.let { file ->
        runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            if (options.outWidth > 0 && options.outHeight > 0) {
                options.outWidth.toFloat() / options.outHeight
            } else {
                null
            }
        }.getOrNull()
    }

/** 上限调整：滑杆粒度太细，这里用 10 条一档的“减 / 加”按钮。 */
@Composable
private fun MaxEntriesControls(
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    val min = ClipboardMaxEntriesRange.first
    val max = ClipboardMaxEntriesRange.last
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PressIconButton(onClick = { onValueChange((value - 10).coerceAtLeast(min)) }, enabled = value > min) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            text = stringResource(R.string.clipboard_max_entries_value, value),
            style = MaterialTheme.typography.bodyLarge,
        )
        PressIconButton(onClick = { onValueChange((value + 10).coerceAtMost(max)) }, enabled = value < max) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}
