package hunoia.luno.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaron.compose.component.UDFComponent
import hunoia.luno.R
import hunoia.luno.actions.library.ActionLibraryScreen
import hunoia.luno.bridge.system.gotoAccessibilitySettings
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.GestureButton
import hunoia.luno.config.model.HomeFeature
import hunoia.luno.config.model.SubGesture
import hunoia.luno.config.model.pagesWithoutEntry
import hunoia.luno.config.model.sanitized
import hunoia.luno.domain.system.PermissionStateUseCase
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.facade.missingHomePermissions
import hunoia.luno.records.RecordCenterScreen
import hunoia.luno.records.todo.TodoListContent
import hunoia.luno.ui.component.FloatingBottomBarDefaults
import hunoia.luno.ui.component.HomeDock
import hunoia.luno.ui.component.HomeDockSide
import hunoia.luno.ui.component.HomeDockSlot
import hunoia.luno.ui.component.HomeDockTab
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoTabPager
import hunoia.luno.ui.component.page.OverscrollEdge
import hunoia.luno.ui.component.page.OverscrollHint
import hunoia.luno.ui.component.page.OverscrollOpenSpec
import hunoia.luno.ui.component.page.TabSwitchAxis
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.navigation.ACTION_LIBRARY_ENTRY_ID
import hunoia.luno.ui.navigation.PendingHomeTab
import hunoia.luno.ui.settings.action.ActionSettingsTab
import hunoia.luno.ui.theme.BottomBarPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.DockBallSize
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockOverlayGap
import hunoia.luno.ui.theme.TileInnerPadding
import kotlinx.coroutines.launch

enum class MainTab(val icon: LunoIcon) {
    Home(LunoIcons.Home),
    Ledger(LunoIcons.AccountBalanceWallet),
    Todos(LunoIcons.Checklist),
    Records(LunoIcons.Today),
    Notes(LunoIcons.Description),
    ActionLibrary(LunoIcons.LibraryBooks),
    Settings(LunoIcons.Settings),
    ;

    companion object {
        /** 旧版本存过已被删掉的一级页名（如 Habits）：恢复时丢弃，由调用方回落默认页。 */
        fun fromSavedName(name: String): MainTab? = runCatching { valueOf(name) }.getOrNull()
    }
}

/** tab 的无障碍文案；标题栏标题另有映射（Home 用 home_title 即应用名）。 */
val MainTab.contentDescriptionRes: Int
    get() = when (this) {
        MainTab.Home -> R.string.home_tab
        MainTab.Ledger -> hunoia.luno.records.R.string.ledger_title
        MainTab.Todos -> hunoia.luno.records.R.string.todo_list_title
        MainTab.Records -> hunoia.luno.records.R.string.record_center_title
        MainTab.Notes -> hunoia.luno.records.R.string.note_title
        MainTab.ActionLibrary -> hunoia.luno.actions.R.string.action_library
        MainTab.Settings -> R.string.settings
    }

/** 顶栏标题：每个页面用自己的标题，主页用应用名。 */
val MainTab.titleRes: Int
    get() = when (this) {
        MainTab.Home -> R.string.home_title
        else -> contentDescriptionRes
    }

/**
 * 「边缘继续滑打开页面」接管的一级页：六个一级页都参与。
 *
 * 全部参与是刻意的：越界打开的目标可以是任意一级页（设置 / 动作库也在配置范围内），
 * 进入后必须还能反向滑回原页，否则「回原页」这条路只在部分目标上成立。
 */
val OverscrollScope: Set<MainTab> = MainTab.entries.toSet()

/**
 * 系统返回键在主页外壳里的落点：
 * - 弹层开着 → null，先关弹层（ui-guidelines §3.2 第 5 条：返回键先关弹层再退页面）；
 * - 越界滑开的页 → 原页（`overscrollOrigin` 非空时优先，与「顶部继续下滑」同一条落点）；
 * - 非配置主页 tab → 配置主页；
 * - 已停在配置主页 → null，不拦截，交给系统退出应用。
 */
fun homeBackTargetTab(
    current: MainTab,
    overlayOpen: Boolean,
    homeTab: MainTab,
    overscrollOrigin: MainTab? = null,
): MainTab? = when {
    overlayOpen -> null
    overscrollOrigin != null && overscrollOrigin != current -> overscrollOrigin
    current != homeTab -> homeTab
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavToGestureButtonSettings: (GestureButton) -> Unit,
    onNavToSubGestureEditor: (String) -> Unit,
    onNavToGlobalZoneEditor: (String) -> Unit = {},
    onNavToSearchEngines: () -> Unit = {},
    onNavToFloatBallSettings: () -> Unit = {},
    onNavToNotificationCapsuleSettings: () -> Unit = {},
    onNavToAlertPresetLibrary: () -> Unit = {},
    onNavToAlertPaletteManager: () -> Unit = {},
    onNavToActionAlert: () -> Unit = {},
    onNavToLockAlert: () -> Unit = {},
    onNavToButtonAlert: () -> Unit = {},
    onNavToButtonVisibility: () -> Unit = {},
    onNavToActionPanels: () -> Unit = {},
    onNavToMiniWindowSettings: () -> Unit = {},
    onNavToPointerSettings: () -> Unit = {},
    onNavToDynamicShortcuts: () -> Unit = {},
    onNavToRecentsGestureSettings: () -> Unit = {},
    onNavToAppearanceSettings: () -> Unit = {},
    onNavToRecognition: () -> Unit = {},
    onNavToActionSelect: () -> Unit = {},
    onNavToPrivilegedPermissions: () -> Unit = {},
    onNavToAccessibilityManager: () -> Unit = {},
    onNavToPersistentNotificationSettings: () -> Unit = {},
    onNavToNotificationSettings: () -> Unit = {},
    onNavToStatusBarIconSettings: () -> Unit = {},
    onNavToLogSettings: () -> Unit = {},
    onNavToAutoBackup: () -> Unit = {},
    onNavToClipboard: () -> Unit = {},
    onNavToAppControl: () -> Unit = {},
    onNavToHabitEdit: (habitId: String?) -> Unit = {},
    onNavToHabitDetail: (habitId: String) -> Unit = {},
    onNavToHabitList: () -> Unit = {},
    onNavToTodoSettings: () -> Unit = {},
    onNavToTrendEdit: (metricId: String?) -> Unit = {},
    onNavToTrendDetail: (metricId: String) -> Unit = {},
    onNavToTrendBatch: () -> Unit = {},
    onNavToTrendCompare: () -> Unit = {},
    onNavToLedgerCategories: () -> Unit = {},
    onNavToLedgerAccountDetail: (accountId: String) -> Unit = {},
    onNavToLedgerStats: (java.time.YearMonth) -> Unit = {},
    onNavToNoteEdit: (noteId: String?) -> Unit = {},
    onNavToNotesArchive: () -> Unit = {},
    onNavToScreenPickSettings: () -> Unit = {},
    onNavToModelSettings: () -> Unit = {},
    onNavToActionLibraryEdit: (String, String?) -> Unit = { _, _ -> },
    vmFactory: (hunoia.luno.facade.Facades) -> HomeVM = { HomeVM(it) },
) {
    val facades = LocalFacades.current
    val vm: HomeVM = viewModel { vmFactory(facades) }
    val advancedSettings by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    // 主页只决定启动与返回落点；两球停靠栏的编排放进 homeDockTabs。
    val configuredHomeTab = advancedSettings.homeTab.toMainTab()
    val plan = advancedSettings.homeDockTabs.toPlan()
    // 不在底栏、也没有越界路径的一级页：只剩「设置 → 功能」组一个入口（那里列出来）。
    val entrylessPages = pagesWithoutEntry(
        advancedSettings.homeDockTabs,
        advancedSettings.overscrollPage,
    )
    // 部件 / 快捷方式冷启动：`MainActivity` 在 setContent 前已写好目标 tab，初始状态直接用它，
    // 首帧就落在目标页，不再先画配置主页、等 LaunchedEffect 消费后才切。热启动仍走下面的 pending。
    val startTab = PendingHomeTab.requested.value ?: configuredHomeTab
    val homeListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val ledgerListState = rememberLazyListState()
    val todoListState = rememberLazyListState()
    val notesListState = androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState()
    val recordListState = rememberLazyListState()
    val navigationWindowInsets = WindowInsets.navigationBars.only(
        WindowInsetsSides.Bottom,
    )
    var mainTab by rememberSaveable(
        stateSaver = Saver(
            save = { it.name },
            restore = { MainTab.fromSavedName(it) ?: startTab },
        ),
    ) { mutableStateOf(startTab) }
    // 左球 / 中球收起时分别显示各自组上次停留的页面；组内已没有该页时由 collapsedBallTab 回退。
    var lastNavTab by rememberSaveable(
        stateSaver = Saver(
            save = { it.name },
            restore = { MainTab.fromSavedName(it) ?: plan.left.firstOrNull() ?: MainTab.Home },
        ),
    ) {
        mutableStateOf(
            startTab.takeIf { it in plan.left } ?: plan.left.firstOrNull() ?: MainTab.Home,
        )
    }
    var lastRecordTab by rememberSaveable(
        stateSaver = Saver(
            save = { it.name },
            restore = { MainTab.fromSavedName(it) ?: plan.right.firstOrNull() ?: MainTab.Ledger },
        ),
    ) {
        mutableStateOf(
            startTab.takeIf { it in plan.right } ?: plan.right.firstOrNull() ?: MainTab.Ledger,
        )
    }
    // 功能球在待办页触发新建：递增一次，嵌入的待办内容消费后归零。
    var todoAddRequest by rememberSaveable { mutableIntStateOf(0) }
    // 记账页同款：功能球 / 记录中心快记把请求数 +1，记账内容消费后归零。
    var ledgerAddRequest by rememberSaveable { mutableIntStateOf(0) }
    // 笔记页同款：功能球 / 记录页快记请求 +1，笔记内容消费后归零。
    var notesAddRequest by rememberSaveable { mutableIntStateOf(0) }
    // 记账顶栏搜索：请求数 +1 展开搜索态；展开时整根顶栏隐藏（内容层接管）。
    var ledgerSearchRequest by rememberSaveable { mutableIntStateOf(0) }
    var ledgerSearchActive by rememberSaveable { mutableStateOf(false) }
    var expandedGestureSection by rememberSaveable(
        stateSaver = Saver(
            save = { it?.name ?: "" },
            restore = { name -> if (name.isEmpty()) null else GesturePanelSection.valueOf(name) },
        ),
    ) { mutableStateOf<GesturePanelSection?>(GesturePanelSection.TouchButton) }
    var colorPickerTarget by remember { mutableStateOf<Any?>(null) }
    var showRuntimeSheet by rememberSaveable { mutableStateOf(false) }
    // 记账资产面板编排器：非 UI 状态（进度/拖动标记在 controller 内部）；面板层走 floatingContent 槽。
    // 必须 saveable：点账户进详情会销毁 Home 组合，普通 remember 返回时面板已关（落回记账主页）。
    val ledgerAssetsController = rememberSaveable(
        saver = hunoia.luno.records.ledger.LedgerAssetsPanelController.Saver,
    ) { hunoia.luno.records.ledger.LedgerAssetsPanelController() }
    // 记账页顶栏 ⋮ 的导入 / 导出会话（SAF 启动器 + 导入预览）；弹层挂在下面的 dialogs 槽。
    val ledgerDataTransfer = hunoia.luno.records.ledger.rememberLedgerDataTransfer()
    val scope = rememberCoroutineScope()
    // 上一次的已分配集合：配置页打开时 HomeScreen 可能被销毁，必须 saveable 才能识别
    // 「当前页被移出底栏」；越界滑到未分配页时它不在旧集合里，不会被弹回默认主页。
    var previousAssigned by rememberSaveable(
        stateSaver = Saver(
            save = { tabs -> tabs.joinToString(",") { it.name } },
            restore = { text ->
                text.split(',')
                    .mapNotNull { name ->
                        name.takeIf { it.isNotEmpty() }
                            ?.let { runCatching { MainTab.valueOf(it) }.getOrNull() }
                    }
                    .toSet()
            },
        ),
    ) { mutableStateOf(plan.all.toSet()) }
    val context = LocalContext.current

    // 边缘继续滑打开页面：越界打开时记下来路，顶部继续下滑 / 返回键都回这一页。
    // 只记一层（见 OverscrollNav）：越界打开是「顺手瞥一眼」，不做导航栈。
    var overscrollOrigin by rememberSaveable(
        stateSaver = Saver(
            save = { it?.name ?: "" },
            restore = { name ->
                name.takeIf { it.isNotEmpty() }?.let { runCatching { MainTab.valueOf(it) }.getOrNull() }
            },
        ),
    ) { mutableStateOf<MainTab?>(null) }
    // 本次切页的轴向：越界滑开 / 回原页是纵向，其余（底栏、返回键回默认页）是横向。
    // 与 mainTab 在同一次事件里一起改，保证转场读到的轴向和落点是一致的。
    var tabAxis by remember { mutableStateOf<TabSwitchAxis>(TabSwitchAxis.Horizontal) }

    // 只切页、不碰轴向：越界结算先定轴向，再走这里落地。
    fun moveToTab(tab: MainTab) {
        mainTab = tab
        when (plan.sideOf(tab)) {
            HomeDockSide.NAV -> lastNavTab = tab
            HomeDockSide.SECONDARY -> lastRecordTab = tab
            null -> Unit
        }
    }

    // 选页统一入口：底栏 / 返回键 / 外部请求都走这里，横向翻页并清空越界来路。
    fun selectTab(tab: MainTab) {
        tabAxis = TabSwitchAxis.Horizontal
        overscrollOrigin = null
        moveToTab(tab)
    }

    // 越界结算：按 [decideOverscroll] 的结果切页并换轴向；回原页时来路已由 decision 清空。
    fun applyOverscroll(edge: OverscrollEdge) {
        val decision = decideOverscroll(
            current = mainTab,
            edge = edge,
            settings = advancedSettings.overscrollPage,
            nav = overscrollOrigin?.let(::OverscrollNav),
        ) ?: return
        // 打开：新页从越界那一侧进来。回原页：统一从顶部进来（与手势同向）。
        tabAxis = TabSwitchAxis.Vertical(
            fromTop = if (decision.nextNav == null) true else decision.edge == OverscrollEdge.Top,
        )
        overscrollOrigin = decision.nextNav?.origin
        moveToTab(decision.target)
    }

    // 离开记账页时收起搜索态：回来仍是执行面，不残留隐藏顶栏的状态。
    LaunchedEffect(mainTab) {
        if (mainTab != MainTab.Ledger) ledgerSearchActive = false
    }

    // 配置变更把当前页移出底栏：回默认主页（若仍分配）或第一个已分配页。
    LaunchedEffect(plan) {
        if (shouldJumpAfterArrangementChange(previousAssigned, plan, mainTab)) {
            selectTab(fallbackTab(plan, configuredHomeTab))
        }
        previousAssigned = plan.all.toSet()
    }

    // 桌面部件 / 动作面板 / 提醒通知要求「打开主页并停在某个 tab」。
    val pendingHomeTab by PendingHomeTab.requested.collectAsStateWithLifecycle()
    LaunchedEffect(pendingHomeTab) {
        val tab = pendingHomeTab ?: return@LaunchedEffect
        PendingHomeTab.consume()
        selectTab(tab)
    }

    // 越界指示的目标页：两个方向各算一次，没配 / 就是当前页时返回 null（该方向不接管）。
    // 标题在组合期先解析成字符串（hintOf 在滚动手势里调用，不能读 Composable 资源）。
    val tabLabels = MainTab.entries.associateWith { stringResource(it.contentDescriptionRes) }
    val overscrollSpec = if (mainTab !in OverscrollScope) {
        null
    } else {
        OverscrollOpenSpec(
            hintOf = { edge ->
                decideOverscroll(
                    current = mainTab,
                    edge = edge,
                    settings = advancedSettings.overscrollPage,
                    nav = overscrollOrigin?.let(::OverscrollNav),
                )?.let { decision ->
                    OverscrollHint(
                        icon = decision.target.icon,
                        label = tabLabels.getValue(decision.target),
                    )
                }
            },
            onOpen = { edge -> applyOverscroll(edge) },
        )
    }

    DisposableEffect(Unit) {
        onDispose { vm.collapseAll() }
    }

    UDFComponent(
        component = vm.udfComponent,
        onEvent = { event ->
            when (event) {
                is UiEvent.ScrollToBottom -> {
                    val totalItems = homeListState.layoutInfo.totalItemsCount
                    if (totalItems > 0) {
                        homeListState.animateScrollToItem(
                            index = totalItems - 1,
                            scrollOffset = Int.MAX_VALUE,
                        )
                    }
                }
            }
        },
    ) { uiState ->
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(key1 = lifecycleOwner) {
            // 服务连接就绪/断开时主动刷新状态卡：冷启动时 bind 是异步的，
            // 首次读取会误报「暂不可用」，不能等下次 ON_RESUME 才纠正。
            // repeatOnLifecycle 是挂起阻塞的，必须并行 launch 才不会饿死订阅。
            launch {
                PermissionStateUseCase.dispatchReadyFlow.collect { vm.updatePermissionState() }
            }
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.updatePermissionState()
                vm.refreshShizukuStatus()
                vm.onHomeResumed {
                    showToast(R.string.gesture_switch_retry_failed)
                }
            }
        }

        // 系统返回键：面板开着先关面板；越界滑开的页先回原页；否则非主页 tab 先回主页，主页才退出应用；弹层开着时先关弹层。
        val originForBack = overscrollOrigin
        val homeBackTarget = homeBackTargetTab(
            current = mainTab,
            overlayOpen = colorPickerTarget != null ||
                uiState.renameDialogTarget != null ||
                showRuntimeSheet ||
                ledgerAssetsController.visible ||
                (mainTab == MainTab.Ledger && ledgerSearchActive),
            homeTab = configuredHomeTab,
            overscrollOrigin = originForBack,
        )
        BackHandler(enabled = homeBackTarget != null) {
            val target = homeBackTarget ?: return@BackHandler
            if (target == originForBack) {
                // 回原页的落点与轴向跟「顶部继续下滑」完全一致：统一从顶部进来。
                tabAxis = TabSwitchAxis.Vertical(fromTop = true)
                overscrollOrigin = null
                moveToTab(target)
            } else {
                selectTab(target)
            }
        }

        LunoPage(
            title = stringResource(mainTab.titleRes),
            // 记账搜索态整根隐藏顶栏：内容层从状态栏下方接搜索胶囊。
            showTopBar = !(mainTab == MainTab.Ledger && ledgerSearchActive),
            // 首帧兜底：停靠栏实测到之前的近似高度（胶囊 + 内边距 + 底栏留白）。
            bottomBarInitialHeight = DockCapsuleHeight + TileInnerPadding * 2 + BottomBarPadding,
            overscrollOpen = overscrollSpec,
            floatingContent = { LedgerAssetsFloatingContent(ledgerAssetsController, mainTab == MainTab.Ledger, onNavToLedgerAccountDetail) },
            actions = {
                // 记录页的「设置」入口：执行面（今天的打卡 / 待办）与设置分开，管理项进二级页
                // （ui-guidelines §3.1 模板选择：普通设置页用 LunoPage，不塞进行内）。
                // 记账页顶栏只放资产 / 分类两个二级入口，「记一笔」走底栏功能球；
                // 待办 tab 齿轮 = 待办设置；记录页的对比 / 批量记录见下面的分支。
                val openSettings: (() -> Unit)? = when (mainTab) {
                    MainTab.Todos -> onNavToTodoSettings
                    else -> null
                }
                openSettings?.let { onClick ->
                    PressIconButton(onClick = onClick) {
                        Icon(
                            imageVector = LunoIcons.Settings.vector,
                            contentDescription = stringResource(
                                hunoia.luno.records.R.string.todo_settings_title,
                            ),
                        )
                    }
                }
                if (mainTab == MainTab.Records) {
                    PressIconButton(onClick = onNavToTrendCompare) {
                        Icon(
                            imageVector = LunoIcons.CompareArrows.vector,
                            contentDescription = stringResource(
                                hunoia.luno.records.R.string.trend_compare_title,
                            ),
                        )
                    }
                    PressIconButton(onClick = onNavToTrendBatch) {
                        Icon(
                            imageVector = LunoIcons.Edit.vector,
                            contentDescription = stringResource(
                                hunoia.luno.records.R.string.trend_batch_title,
                            ),
                        )
                    }
                }
                if (mainTab == MainTab.Notes) {
                    PressIconButton(onClick = onNavToNotesArchive) {
                        Icon(
                            imageVector = LunoIcons.History.vector,
                            contentDescription = stringResource(
                                hunoia.luno.records.R.string.note_archive_title,
                            ),
                        )
                    }
                }
                if (mainTab == MainTab.Ledger) {
                    LedgerTopBarActions(
                        onSearch = { ledgerSearchRequest++ },
                        onCategories = onNavToLedgerCategories,
                        onOpenAssets = { ledgerAssetsController.settle(open = true, scope) },
                        dataTransfer = ledgerDataTransfer,
                    )
                }
            },
            sheets = {
                if (colorPickerTarget != null) {
                    val scheme = MaterialTheme.colorScheme
                    ColorPickerBottomSheet(
                        onDismissRequest = { colorPickerTarget = null },
                        onCopyColor = { hex ->
                            hunoia.luno.clipboard.ClipboardCenter.writeTextImmediate(hex, "Luno color")
                        },
                        onColorSelected = { selection ->
                            val colorSpec = selection.toColorSpec(scheme)
                            when (val target = colorPickerTarget) {
                                is GestureButton -> vm.updateGestureButtonColor(target, colorSpec)
                                is SubGesture -> vm.updateSubGestureColor(target, colorSpec)
                            }
                            colorPickerTarget = null
                        },
                        initialSelection = when (val target = colorPickerTarget) {
                            is GestureButton -> target.colorSpec.toInitialSelection(
                                scheme = scheme,
                                primaryFallback = true,
                            )

                            is SubGesture -> target.colorSpec.toInitialSelection(
                                scheme = scheme,
                                primaryFallback = true,
                            )

                            else -> ColorSelection.Custom(MaterialTheme.colorScheme.primary)
                        },
                    )
                }
                if (showRuntimeSheet) {
                    HomeRuntimeStatusSheet(
                        runtimeStatus = uiState.runtimeStatus,
                        isGestureSwitchEnabled = uiState.isGestureSwitchEnabled,
                        onGestureSwitchChange = { enabled ->
                            vm.onGestureSwitchChange(enabled) { context.gotoAccessibilitySettings() }
                        },
                        isKeepAliveEnabled = uiState.isKeepAliveEnabled,
                        onKeepAliveChange = { enabled -> vm.setKeepAlive(enabled) },
                        onOpenAccessibility = { context.gotoAccessibilitySettings() },
                        onDismissRequest = { showRuntimeSheet = false },
                    )
                }
            },
            dialogs = {
                RenameDialog(
                    target = uiState.renameDialogTarget,
                    onDismissRequest = { vm.hideRenameDialog() },
                    onConfirm = { target, name -> vm.doRename(target, name) },
                )
                hunoia.luno.records.ledger.LedgerDataTransferDialogs(ledgerDataTransfer)
            },
            bottomBar = { hazeState ->
                val libraryTypeMenu = rememberLunoMenuState()
                val recordAddMenu = rememberLunoMenuState()
                // 动作库 / 记录页的功能球按下即弹菜单；离开该页时顺手关掉，避免回来时菜单还挂着。
                LaunchedEffect(mainTab) {
                    if (mainTab != MainTab.ActionLibrary) libraryTypeMenu.dismiss()
                    if (mainTab != MainTab.Records) recordAddMenu.dismiss()
                }
                // 收起球显示该组当前 / 上次页；空组没有球，连槽位一起不传。
                val leftSlot = collapsedBallTab(mainTab, plan.left, lastNavTab)?.let { ballTab ->
                    HomeDockSlot(
                        tabs = plan.left.map { tab ->
                            HomeDockTab(
                                id = tab.name,
                                icon = tab.icon,
                                label = stringResource(tab.contentDescriptionRes),
                            )
                        },
                        selectedIndex = plan.left.indexOf(mainTab).takeIf { it >= 0 } ?: 0,
                        ballIcon = ballTab.icon,
                        ballLabel = stringResource(
                            R.string.home_dock_nav_ball,
                            stringResource(ballTab.contentDescriptionRes),
                        ),
                        ballClickLabel = stringResource(
                            R.string.home_dock_ball_open,
                            stringResource(ballTab.contentDescriptionRes),
                        ),
                        ballActive = plan.left.size == 1 && ballTab == mainTab,
                        onBallClick = { selectTab(ballTab) },
                        onTabSelected = { index -> selectTab(plan.left[index]) },
                    )
                }
                val rightSlot = collapsedBallTab(mainTab, plan.right, lastRecordTab)?.let { ballTab ->
                    HomeDockSlot(
                        tabs = plan.right.map { tab ->
                            HomeDockTab(
                                id = tab.name,
                                icon = tab.icon,
                                label = stringResource(tab.contentDescriptionRes),
                            )
                        },
                        selectedIndex = plan.right.indexOf(mainTab).takeIf { it >= 0 } ?: 0,
                        ballIcon = ballTab.icon,
                        ballLabel = stringResource(
                            R.string.home_dock_record_ball,
                            stringResource(ballTab.contentDescriptionRes),
                        ),
                        ballClickLabel = stringResource(
                            R.string.home_dock_ball_open,
                            stringResource(ballTab.contentDescriptionRes),
                        ),
                        ballActive = plan.right.size == 1 && ballTab == mainTab,
                        onBallClick = { selectTab(ballTab) },
                        onTabSelected = { index -> selectTab(plan.right[index]) },
                    )
                }

                // 功能球跟随当前页：动作库弹类型菜单、记录页新建、记账 / 待办直接开录入；
                // 主页 / 设置没有可添加内容，整颗球隐藏。
                val functionBall = when (mainTab) {
                    MainTab.ActionLibrary -> DockFunctionBall(
                        icon = LunoIcons.Add,
                        label = stringResource(hunoia.luno.actions.R.string.action_library_add),
                        onClick = {},
                    )

                    MainTab.Ledger -> DockFunctionBall(
                        icon = LunoIcons.Add,
                        label = stringResource(hunoia.luno.records.R.string.ledger_add_entry),
                        onClick = { ledgerAddRequest++ },
                    )

                    MainTab.Todos -> DockFunctionBall(
                        icon = LunoIcons.PlaylistAdd,
                        label = stringResource(hunoia.luno.records.R.string.todo_add),
                        onClick = { todoAddRequest++ },
                    )

                    MainTab.Notes -> DockFunctionBall(
                        icon = LunoIcons.Add,
                        label = stringResource(hunoia.luno.records.R.string.note_add),
                        onClick = { notesAddRequest++ },
                    )

                    MainTab.Records -> DockFunctionBall(
                        icon = LunoIcons.Add,
                        label = stringResource(hunoia.luno.records.R.string.record_center_add),
                        onClick = {},
                    )

                    MainTab.Home, MainTab.Settings -> null
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = BottomBarPadding)
                        // 横屏刘海/挖孔：横向安全区也要让开，否则球会压到挖孔里。
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                        )
                        .windowInsetsPadding(navigationWindowInsets),
                ) {
                    HomeDock(
                        left = leftSlot,
                        right = rightSlot,
                        expandedSide = expandedSide(mainTab, plan),
                        functionBallIcon = functionBall?.icon ?: LunoIcons.Add,
                        functionBallLabel = functionBall?.label.orEmpty(),
                        onFunctionBallClick = functionBall?.onClick ?: {},
                        showFunctionBall = functionBall != null,
                        hazeState = hazeState,
                        functionMenuState = when (mainTab) {
                            MainTab.ActionLibrary -> libraryTypeMenu
                            MainTab.Records -> recordAddMenu
                            else -> null
                        },
                        functionMenu = {
                            when (mainTab) {
                                MainTab.ActionLibrary -> LibraryTypeMenu(
                                    state = libraryTypeMenu,
                                    onSelect = { typeId ->
                                        onNavToActionLibraryEdit(ACTION_LIBRARY_ENTRY_ID, typeId)
                                    },
                                )

                                MainTab.Records -> RecordAddMenu(
                                    state = recordAddMenu,
                                    onHabit = { onNavToHabitEdit(null) },
                                    onTodo = {
                                        selectTab(MainTab.Todos)
                                        todoAddRequest++
                                    },
                                    onMetric = { onNavToTrendEdit(null) },
                                    onNote = {
                                        selectTab(MainTab.Notes)
                                        notesAddRequest++
                                    },
                                )

                                else -> Unit
                            }
                        },
                        colors = FloatingBottomBarDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            activeContentColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            },
        ) {
            LunoTabPager(
                tabs = MainTab.entries,
                selected = mainTab,
                axis = tabAxis,
            ) { tab ->
                when (tab) {
                    MainTab.Home -> list(state = homeListState) {
                        block(key = "runtime_status") {
                            HomeRuntimeStatusCard(
                                runtimeStatus = uiState.runtimeStatus,
                                onPrimaryAction = {
                                    when (uiState.runtimeStatus.primaryIssue) {
                                        HomePrimaryIssue.AccessibilityDisabled,
                                        HomePrimaryIssue.GestureDisabled,
                                        -> vm.onGestureSwitchChange(true) { context.gotoAccessibilitySettings() }

                                        HomePrimaryIssue.KeepAliveDisabled -> vm.setKeepAlive(true)

                                        HomePrimaryIssue.None -> showRuntimeSheet = true
                                    }
                                },
                                onOpenDetail = { showRuntimeSheet = true },
                            )
                        }

                        block(key = "permission_status") {
                            // 权限状态卡：一行摘要 + 一键授权；无缺失时不组合（不占空间）。
                            val missing = uiState.privilegedPermissionStatus.missingHomePermissions()
                            if (missing.isNotEmpty()) {
                                HomePermissionStatusCard(
                                    missingCount = missing.size,
                                    shizukuReady = uiState.shizukuStatus.isReady,
                                    isGranting = uiState.isGrantingPermissions,
                                    onOpen = onNavToPrivilegedPermissions,
                                    onGrant = {
                                        // Shizuku 不可用时跳授权页：修 Shizuku 的入口在那里。
                                        if (uiState.shizukuStatus.isReady) {
                                            vm.grantMissingHomePermissions()
                                        } else {
                                            onNavToPrivilegedPermissions()
                                        }
                                    },
                                )
                            }
                        }

                        block(key = "feature_bar") {
                            // 功能区：数量 / 顺序由 homeFeatureBar 决定（可调，非固定两张）；
                            // 空列表 = 整区隐藏（含标题）。卡片纯跳转，管理在设置「主页功能区」。
                            val featureBar = advancedSettings.homeFeatureBar.sanitized()
                            if (featureBar.items.isNotEmpty()) {
                                Column {
                                    LunoSectionTitle(
                                        title = stringResource(R.string.home_section_feature),
                                        topSpacing = CardInnerSpacing,
                                    )
                                    HomeFeatureCardRow(
                                        features = featureBar.items,
                                        onOpen = { feature ->
                                            when (feature) {
                                                HomeFeature.Palette -> onNavToAlertPaletteManager()
                                                HomeFeature.AlertEffect -> onNavToAlertPresetLibrary()
                                                HomeFeature.Appearance -> onNavToAppearanceSettings()
                                                HomeFeature.SearchEngine -> onNavToSearchEngines()
                                                HomeFeature.DispatchRules -> onNavToRecognition()
                                                HomeFeature.Clipboard -> onNavToClipboard()
                                                HomeFeature.AppFreeze -> onNavToAppControl()
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        block(key = "gesture_panel") {
                            GesturePanel(
                                gestureButtons = uiState.gestureButtons,
                                subGestures = uiState.subGestures,
                                globalZones = uiState.globalZones,
                                expandedSection = expandedGestureSection,
                                onExpandedChange = { expandedGestureSection = it },
                                onGestureButtonClick = onNavToGestureButtonSettings,
                                onSubGestureClick = onNavToSubGestureEditor,
                                onGlobalZoneClick = onNavToGlobalZoneEditor,
                                onGestureCheckedChange = { button, enabled -> vm.onGestureButtonEnabledChange(button, enabled) },
                                onSubCheckedChange = { gesture, enabled -> vm.onSubGestureEnabledChange(gesture, enabled) },
                                onGlobalZoneCheckedChange = { zone, enabled ->
                                    vm.onGlobalZoneEnabledChange(zone, enabled)
                                },
                                onGlobalZoneRename = { zone ->
                                    vm.showRenameDialog(RenameTarget.GlobalZone(zone = zone))
                                },
                                onAddGesture = {
                                    // 点「+」添加后展开当前列，让新触钮立即可见。
                                    expandedGestureSection = GesturePanelSection.TouchButton
                                    vm.addGestureButton()
                                },
                                onAddSub = {
                                    val id = java.util.UUID.randomUUID().toString()
                                    // 点「+」添加后展开当前列，让新子手势立即可见。
                                    expandedGestureSection = GesturePanelSection.SubGesture
                                    vm.addSubGesture(id)
                                },
                                onAddGlobalZone = {
                                    // 点「+」添加后展开当前列，让新识别区立即可见。
                                    expandedGestureSection = GesturePanelSection.GlobalZone
                                    vm.addGlobalZone()
                                },
                                onMarkColorClick = { target ->
                                    colorPickerTarget = target
                                },
                                onGestureButtonRename = { button ->
                                    vm.showRenameDialog(RenameTarget.GestureButton(button = button))
                                },
                                onSubGestureRename = { gesture ->
                                    vm.showRenameDialog(RenameTarget.SubGesture(gesture = gesture))
                                },
                            )
                        }

                        block(key = "data_transfer") {
                            DataTransferGroup(
                                onBackupSettingsClick = onNavToAutoBackup,
                                onActionSelectClick = onNavToActionSelect,
                                onLogSettingsClick = onNavToLogSettings,
                            )
                        }
                    }

                    MainTab.Ledger -> LedgerTabEntry(
                        // 底栏叠在内容之上：撤销条要让开「导航栏 + 停靠栏」。
                        undoBarBottomInset = navigationWindowInsets.asPaddingValues()
                            .calculateBottomPadding() + BottomBarPadding + DockBallSize + DockOverlayGap,
                        panel = ledgerAssetsController,
                        addRequest = ledgerAddRequest,
                        onAddRequestHandled = { ledgerAddRequest = 0 },
                        searchRequest = ledgerSearchRequest,
                        onSearchRequestHandled = { ledgerSearchRequest = 0 },
                        searchActive = ledgerSearchActive,
                        onSearchActiveChange = { ledgerSearchActive = it },
                        onOpenStats = onNavToLedgerStats,
                        onOpenAccount = onNavToLedgerAccountDetail,
                        state = ledgerListState,
                    )

                    MainTab.Todos -> {
                        // 内容画在 Scaffold body 里，底栏是叠在上面的兄弟节点：
                        // 列表底部留白与撤销条都要自己让开「导航栏 + 停靠栏」。
                        // 停靠栏高度恒为 DockBallSize（展开成胶囊也不变）。
                        val navBottom = navigationWindowInsets.asPaddingValues().calculateBottomPadding()
                        TodoListContent(
                            addRequest = todoAddRequest,
                            onAddRequestHandled = { todoAddRequest = 0 },
                            onNewTodo = { todoAddRequest++ },
                            state = todoListState,
                            bottomContentPadding = hunoia.luno.ui.theme.ContentBottom,
                            undoBarBottomInset = navBottom + BottomBarPadding + DockBallSize + DockOverlayGap,
                        )
                    }

                    MainTab.Records -> {
                        val navBottom = navigationWindowInsets.asPaddingValues().calculateBottomPadding()
                        RecordCenterScreen(
                            onOpenHabit = onNavToHabitDetail,
                            onOpenMetric = onNavToTrendDetail,
                            onOpenHabitList = onNavToHabitList,
                            onOpenTodosTab = { selectTab(MainTab.Todos) },
                            onNewHabit = { onNavToHabitEdit(null) },
                            onNewMetric = { onNavToTrendEdit(null) },
                            onOpenLedger = { selectTab(MainTab.Ledger) },
                            onOpenNotes = { selectTab(MainTab.Notes) },
                            // 快记：切到记账 tab 并直接弹录入层。
                            onQuickAddLedger = {
                                selectTab(MainTab.Ledger)
                                ledgerAddRequest++
                            },
                            state = recordListState,
                            undoBarBottomInset = navBottom + BottomBarPadding + DockBallSize + DockOverlayGap,
                        )
                    }

                    MainTab.Notes -> {
                        val navBottom = navigationWindowInsets.asPaddingValues().calculateBottomPadding()
                        hunoia.luno.records.note.NotesTabContent(
                            addRequest = notesAddRequest,
                            onAddRequestHandled = { notesAddRequest = 0 },
                            onNewNote = { onNavToNoteEdit(null) },
                            onOpenNote = { noteId -> onNavToNoteEdit(noteId) },
                            state = notesListState,
                            undoBarBottomInset = navBottom + BottomBarPadding + DockBallSize + DockOverlayGap,
                        )
                    }

                    MainTab.ActionLibrary -> ActionLibraryScreen(
                        listState = libraryListState,
                        onNavToEdit = onNavToActionLibraryEdit,
                    )

                    MainTab.Settings -> ActionSettingsTab(
                        onNavToClipboard = onNavToClipboard,
                        onNavToAppControl = onNavToAppControl,
                        activeHomeFeatures = advancedSettings.homeFeatureBar.sanitized().items.toSet(),
                        pagesWithoutEntry = entrylessPages,
                        // 切外壳 tab：横向翻页，并清掉越界来路（与底栏入口同一条落点）。
                        onOpenPage = { selectTab(it.toMainTab()) },
                        onNavToActionPanels = onNavToActionPanels,
                        onNavToSearchEngines = onNavToSearchEngines,
                        onNavToFloatBallSettings = onNavToFloatBallSettings,
                        onNavToNotificationCapsuleSettings = onNavToNotificationCapsuleSettings,
                        onNavToAlertPresetLibrary = onNavToAlertPresetLibrary,
                        onNavToAlertPaletteManager = onNavToAlertPaletteManager,
                        onNavToActionAlert = onNavToActionAlert,
                        onNavToLockAlert = onNavToLockAlert,
                        onNavToButtonAlert = onNavToButtonAlert,
                        onNavToRecognition = onNavToRecognition,
                        onNavToButtonVisibility = onNavToButtonVisibility,
                        onNavToMiniWindowSettings = onNavToMiniWindowSettings,
                        onNavToPointerSettings = onNavToPointerSettings,
                        onNavToDynamicShortcuts = onNavToDynamicShortcuts,
                        onNavToRecentsGestureSettings = onNavToRecentsGestureSettings,
                        onNavToScreenPickSettings = onNavToScreenPickSettings,
                        onNavToModelSettings = onNavToModelSettings,
                        onNavToPrivilegedPermissions = onNavToPrivilegedPermissions,
                        onNavToAccessibilityManager = onNavToAccessibilityManager,
                        onNavToPersistentNotificationSettings = onNavToPersistentNotificationSettings,
                        onNavToNotificationSettings = onNavToNotificationSettings,
                        onNavToStatusBarIconSettings = onNavToStatusBarIconSettings,
                        onNavToAppearanceSettings = onNavToAppearanceSettings,
                    )
                }
            }
        }
    }
}
