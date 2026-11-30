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
import hunoia.luno.actions.library.libraryCategoryOf
import hunoia.luno.bridge.system.gotoAccessibilitySettings
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.GestureButton
import hunoia.luno.config.model.SubGesture
import hunoia.luno.domain.action.ActionCatalog
import hunoia.luno.domain.system.PermissionStateUseCase
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.missingHomePermissions
import hunoia.luno.gridpanel.habit.HabitListContent
import hunoia.luno.gridpanel.todo.TodoListContent
import hunoia.luno.gridpanel.trend.TrendCenterScreen
import hunoia.luno.ui.component.FloatingBottomBarDefaults
import hunoia.luno.ui.component.HomeDock
import hunoia.luno.ui.component.HomeDockSide
import hunoia.luno.ui.component.HomeDockTab
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoTabPager
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.facade.LocalFacades
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.navigation.ACTION_LIBRARY_ENTRY_ID
import hunoia.luno.ui.navigation.PendingHomeTab
import hunoia.luno.ui.settings.action.ActionSettingsTab
import hunoia.luno.ui.theme.BottomBarPadding
import hunoia.luno.ui.theme.DockBallSize
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockOverlayGap
import hunoia.luno.ui.theme.TileInnerPadding
import kotlinx.coroutines.launch

enum class MainTab(
    val icon: LunoIcon,
    /** 属于哪颗导航球：左主导航 / 中记录导航。 */
    val group: HomeDockSide,
) {
    Home(LunoIcons.Home, HomeDockSide.NAV),
    Habits(LunoIcons.CheckCircle, HomeDockSide.SECONDARY),
    Todos(LunoIcons.Checklist, HomeDockSide.SECONDARY),
    Records(LunoIcons.Today, HomeDockSide.SECONDARY),
    ActionLibrary(LunoIcons.LibraryBooks, HomeDockSide.NAV),
    Settings(LunoIcons.Settings, HomeDockSide.NAV),
}

/** tab 的无障碍文案；标题栏标题另有映射（Home 用 home_title 即应用名）。 */
val MainTab.contentDescriptionRes: Int
    get() = when (this) {
        MainTab.Home -> R.string.home_tab
        MainTab.Habits -> hunoia.luno.gridpanel.R.string.habit_list_title
        MainTab.Todos -> hunoia.luno.gridpanel.R.string.todo_list_title
        MainTab.Records -> hunoia.luno.gridpanel.R.string.record_center_title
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
 * 导航球收起时显示哪一页，也就是点它之后会切到哪一页：
 * - 当前页就在该球组内 → 当前页（点球只展开胶囊）；
 * - 当前页在组外 → 回到该组上次停留的页面；
 * - 该组还没有有效记忆 → 左组回主页、中组回习惯。
 *
 * 两球都只按各自组记忆；主页设置不影响这里（主页只决定启动与返回落点）。
 */
fun collapsedBallTab(
    current: MainTab,
    group: HomeDockSide,
    lastTabInGroup: MainTab,
): MainTab = when {
    current.group == group -> current
    lastTabInGroup.group == group -> lastTabInGroup
    group == HomeDockSide.NAV -> MainTab.Home
    else -> MainTab.Habits
}

/**
 * 系统返回键在主页外壳里的落点：
 * - 弹层开着 → null，先关弹层（ui-guidelines §3.2 第 5 条：返回键先关弹层再退页面）；
 * - 非配置主页 tab → 配置主页；
 * - 已停在配置主页 → null，不拦截，交给系统退出应用。
 */
fun homeBackTargetTab(
    current: MainTab,
    overlayOpen: Boolean,
    homeTab: MainTab,
): MainTab? = when {
    overlayOpen -> null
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
    onNavToTodoSettings: () -> Unit = {},
    onNavToTrendEdit: (metricId: String?) -> Unit = {},
    onNavToTrendDetail: (metricId: String) -> Unit = {},
    onNavToTrendBatch: () -> Unit = {},
    onNavToTrendCompare: () -> Unit = {},
    onNavToLedger: () -> Unit = {},
    onNavToLedgerCategories: () -> Unit = {},
    onNavToScreenPickSettings: () -> Unit = {},
    onNavToActionLibraryEdit: (String, String?) -> Unit = { _, _ -> },
    vmFactory: (hunoia.luno.facade.Facades) -> HomeVM = { HomeVM(it) },
) {
    val facades = LocalFacades.current
    val vm: HomeVM = viewModel { vmFactory(facades) }
    val advancedSettings by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    // 主页只决定启动与返回落点；两球停靠栏仍按各自组的记忆工作。
    val configuredHomeTab = advancedSettings.homeTab.toMainTab()
    val homeListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val habitListState = rememberLazyListState()
    val todoListState = rememberLazyListState()
    val recordListState = rememberLazyListState()
    val navigationWindowInsets = WindowInsets.navigationBars.only(
        WindowInsetsSides.Bottom,
    )
    var mainTab by rememberSaveable { mutableStateOf(configuredHomeTab) }
    // 三球停靠栏：会话内记住展开的一侧（转屏保持）；首次进入展开配置主页所在组。
    var dockSide by rememberSaveable(
        stateSaver = Saver(
            save = { it.name },
            restore = { HomeDockSide.valueOf(it) },
        ),
    ) { mutableStateOf(configuredHomeTab.group) }
    // 左球 / 中球收起时分别显示各自组上次停留的页面；离开该组后仍然记住。
    var lastNavTab by rememberSaveable(
        stateSaver = Saver(
            save = { it.name },
            restore = { MainTab.valueOf(it) },
        ),
    ) {
        mutableStateOf(
            configuredHomeTab.takeIf { it.group == HomeDockSide.NAV } ?: MainTab.Home,
        )
    }
    var lastRecordTab by rememberSaveable(
        stateSaver = Saver(
            save = { it.name },
            restore = { MainTab.valueOf(it) },
        ),
    ) {
        mutableStateOf(
            configuredHomeTab.takeIf { it.group == HomeDockSide.SECONDARY } ?: MainTab.Habits,
        )
    }
    // 功能球在待办页触发新建：递增一次，嵌入的待办内容消费后归零。
    var todoAddRequest by rememberSaveable { mutableIntStateOf(0) }
    var expandedGestureSection by rememberSaveable(
        stateSaver = Saver(
            save = { it?.name ?: "" },
            restore = { name -> if (name.isEmpty()) null else GesturePanelSection.valueOf(name) },
        ),
    ) { mutableStateOf<GesturePanelSection?>(GesturePanelSection.TouchButton) }
    var colorPickerTarget by remember { mutableStateOf<Any?>(null) }
    val context = LocalContext.current

    // 选页统一入口：tab 决定哪颗球展开，并更新该球所在组的上次页记忆。
    fun selectTab(tab: MainTab) {
        mainTab = tab
        dockSide = tab.group
        when (tab.group) {
            HomeDockSide.NAV -> lastNavTab = tab
            HomeDockSide.SECONDARY -> lastRecordTab = tab
        }
    }

    // 桌面部件 / 动作面板 / 提醒通知要求「打开主页并停在某个 tab」。
    val pendingHomeTab by PendingHomeTab.requested.collectAsStateWithLifecycle()
    LaunchedEffect(pendingHomeTab) {
        val tab = pendingHomeTab ?: return@LaunchedEffect
        PendingHomeTab.consume()
        selectTab(tab)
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

        // 系统返回键：非主页 tab 先回主页，主页才退出应用；弹层开着时先关弹层。
        val homeBackTarget = homeBackTargetTab(
            mainTab,
            colorPickerTarget != null || uiState.renameDialogTarget != null,
            configuredHomeTab,
        )
        BackHandler(enabled = homeBackTarget != null) {
            homeBackTarget?.let(::selectTab)
        }

        LunoPage(
            title = stringResource(mainTab.titleRes),
            // 首帧兜底：停靠栏实测到之前的近似高度（胶囊 + 内边距 + 底栏留白）。
            bottomBarInitialHeight = DockCapsuleHeight + TileInnerPadding * 2 + BottomBarPadding,
            actions = {
                // 记录页的「设置」入口：执行面（今天的打卡 / 待办）与设置分开，管理项进二级页
                // （ui-guidelines §3.1 模板选择：普通设置页用 LunoPage，不塞进行内）。
                // 习惯 tab 不设顶栏入口：行点按进详情页，编辑在详情页顶栏；待办 tab 齿轮 = 待办设置。
                val openSettings: (() -> Unit)? = when (mainTab) {
                    MainTab.Todos -> onNavToTodoSettings
                    else -> null
                }
                openSettings?.let { onClick ->
                    PressIconButton(onClick = onClick) {
                        Icon(
                            imageVector = LunoIcons.Settings.vector,
                            contentDescription = stringResource(
                                hunoia.luno.gridpanel.R.string.todo_settings_title,
                            ),
                        )
                    }
                }
                if (mainTab == MainTab.Records) {
                    PressIconButton(onClick = onNavToTrendCompare) {
                        Icon(
                            imageVector = LunoIcons.CompareArrows.vector,
                            contentDescription = stringResource(
                                hunoia.luno.gridpanel.R.string.trend_compare_title,
                            ),
                        )
                    }
                    PressIconButton(onClick = onNavToTrendBatch) {
                        Icon(
                            imageVector = LunoIcons.Edit.vector,
                            contentDescription = stringResource(
                                hunoia.luno.gridpanel.R.string.trend_batch_title,
                            ),
                        )
                    }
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
            },
            dialogs = {
                RenameDialog(
                    target = uiState.renameDialogTarget,
                    onDismissRequest = { vm.hideRenameDialog() },
                    onConfirm = { target, name -> vm.doRename(target, name) },
                )
            },
            bottomBar = { hazeState ->
                val libraryTypeMenu = rememberLunoMenuState()
                val recordAddMenu = rememberLunoMenuState()
                // 动作库 / 记录页的功能球按下即弹菜单；离开该页时顺手关掉，避免回来时菜单还挂着。
                LaunchedEffect(mainTab) {
                    if (mainTab != MainTab.ActionLibrary) libraryTypeMenu.dismiss()
                    if (mainTab != MainTab.Records) recordAddMenu.dismiss()
                }
                val navTabs = MainTab.entries.filter { it.group == HomeDockSide.NAV }
                val recordTabs = MainTab.entries.filter { it.group == HomeDockSide.SECONDARY }
                // 收起球显示该组上次页，点它就是切到那一页。
                val navBallTab = collapsedBallTab(mainTab, HomeDockSide.NAV, lastNavTab)
                val recordBallTab = collapsedBallTab(mainTab, HomeDockSide.SECONDARY, lastRecordTab)
                val recordSelectedIndex = recordTabs.indexOf(mainTab).takeIf { it >= 0 }
                    ?: recordTabs.indexOf(lastRecordTab).coerceAtLeast(0)

                // 功能球跟随当前页：动作库弹类型菜单、记录页新建、图标用各自的「添加」；
                // 主页 / 设置没有可添加内容，整颗球隐藏。
                val functionBall = when (mainTab) {
                    MainTab.ActionLibrary -> DockFunctionBall(
                        icon = LunoIcons.Add,
                        label = stringResource(hunoia.luno.actions.R.string.action_library_add),
                        onClick = {},
                    )

                    MainTab.Habits -> DockFunctionBall(
                        icon = LunoIcons.AddTask,
                        label = stringResource(hunoia.luno.gridpanel.R.string.habit_add),
                        onClick = { onNavToHabitEdit(null) },
                    )

                    MainTab.Todos -> DockFunctionBall(
                        icon = LunoIcons.PlaylistAdd,
                        label = stringResource(hunoia.luno.gridpanel.R.string.todo_add),
                        onClick = { todoAddRequest++ },
                    )

                    MainTab.Records -> DockFunctionBall(
                        icon = LunoIcons.Add,
                        label = stringResource(hunoia.luno.gridpanel.R.string.record_center_add),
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
                        navTabs = navTabs.map { tab ->
                            HomeDockTab(
                                id = tab.name,
                                icon = tab.icon,
                                label = stringResource(tab.contentDescriptionRes),
                            )
                        },
                        navSelectedIndex = navTabs.indexOf(mainTab).coerceAtLeast(0),
                        onNavSelected = { index -> selectTab(navTabs[index]) },
                        navBallIcon = navBallTab.icon,
                        navBallLabel = stringResource(
                            R.string.home_dock_nav_ball,
                            stringResource(navBallTab.contentDescriptionRes),
                        ),
                        navBallClickLabel = stringResource(R.string.home_dock_nav_ball_expand),
                        onNavBallClick = { selectTab(navBallTab) },
                        secondaryTabs = recordTabs.map { tab ->
                            HomeDockTab(
                                id = tab.name,
                                icon = tab.icon,
                                label = stringResource(tab.contentDescriptionRes),
                            )
                        },
                        secondarySelectedIndex = recordSelectedIndex,
                        onSecondarySelected = { index -> selectTab(recordTabs[index]) },
                        secondaryBallIcon = recordBallTab.icon,
                        secondaryBallLabel = stringResource(
                            R.string.home_dock_record_ball,
                            stringResource(recordBallTab.contentDescriptionRes),
                        ),
                        secondaryBallClickLabel = stringResource(R.string.home_dock_record_ball_expand),
                        onSecondaryBallClick = { selectTab(recordBallTab) },
                        functionBallIcon = functionBall?.icon ?: LunoIcons.Add,
                        functionBallLabel = functionBall?.label.orEmpty(),
                        onFunctionBallClick = functionBall?.onClick ?: {},
                        showFunctionBall = functionBall != null,
                        expandedSide = dockSide,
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
            LunoTabPager(tabs = MainTab.entries, selected = mainTab) { tab ->
                when (tab) {
                    MainTab.Home -> list(state = homeListState) {
                        item(key = "runtime_status") {
                            HomeRuntimeStatusCard(
                                runtimeStatus = uiState.runtimeStatus,
                                isGestureSwitchEnabled = uiState.isGestureSwitchEnabled,
                                onGestureSwitchEnabledChange = { enabled ->
                                    vm.onGestureSwitchChange(enabled) { context.gotoAccessibilitySettings() }
                                },
                            )
                        }

                        item(key = "permission_status") {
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

                        item(key = "settings_group") {
                            HomeSettingsGroup(
                                onClipboardClick = onNavToClipboard,
                                onAppControlClick = onNavToAppControl,
                            )
                        }

                        item(key = "gesture_panel") {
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

                        item(key = "data_transfer") {
                            DataTransferGroup(
                                onBackupSettingsClick = onNavToAutoBackup,
                                onActionSelectClick = onNavToActionSelect,
                                onLogSettingsClick = onNavToLogSettings,
                            )
                        }
                    }

                    MainTab.Habits -> HabitListContent(
                        onOpenHabit = onNavToHabitDetail,
                        onNewHabit = { onNavToHabitEdit(null) },
                        state = habitListState,
                    )

                    MainTab.Todos -> {
                        // 内容画在 Scaffold body 里，底栏是叠在上面的兄弟节点：
                        // 列表底部留白与撤销条都要自己让开「导航栏 + 停靠栏」。
                        // 停靠栏高度恒为 DockBallSize（展开成胶囊也不变）。
                        val navBottom = navigationWindowInsets.asPaddingValues()
                            .calculateBottomPadding()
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
                        val navBottom = navigationWindowInsets.asPaddingValues()
                            .calculateBottomPadding()
                        TrendCenterScreen(
                            onOpenHabit = onNavToHabitDetail,
                            onOpenMetric = onNavToTrendDetail,
                            onOpenHabitsTab = { selectTab(MainTab.Habits) },
                            onOpenTodosTab = { selectTab(MainTab.Todos) },
                            onNewHabit = { onNavToHabitEdit(null) },
                            onNewMetric = { onNavToTrendEdit(null) },
                            onOpenLedger = onNavToLedger,
                            state = recordListState,
                            undoBarBottomInset = navBottom + BottomBarPadding + DockBallSize + DockOverlayGap,
                        )
                    }

                    MainTab.ActionLibrary -> ActionLibraryScreen(
                        listState = libraryListState,
                        onNavToEdit = onNavToActionLibraryEdit,
                    )

                    MainTab.Settings -> ActionSettingsTab(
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

/** 底栏功能球：当前页的「添加」动作；没有可添加内容的页面为 null（整颗球隐藏）。 */
private class DockFunctionBall(
    val icon: LunoIcon,
    val label: String,
    val onClick: () -> Unit,
)

/** 记录页 + 号：新建习惯 / 待办 / 指标。 */
@Composable
private fun RecordAddMenu(
    state: LunoMenuState,
    onHabit: () -> Unit,
    onTodo: () -> Unit,
    onMetric: () -> Unit,
) {
    LunoDropdownMenu(state = state) {
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.gridpanel.R.string.habit_add),
            leadingIcon = { Icon(LunoIcons.AddTask.vector, contentDescription = null) },
            onClick = onHabit,
        )
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.gridpanel.R.string.todo_add),
            leadingIcon = { Icon(LunoIcons.PlaylistAdd.vector, contentDescription = null) },
            onClick = onTodo,
        )
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.gridpanel.R.string.trend_add),
            leadingIcon = { Icon(LunoIcons.AddChart.vector, contentDescription = null) },
            onClick = onMetric,
        )
    }
}

/** 动作库 + 号的类型菜单：LunoDropdownMenu（同规则页优先级菜单风格），锚定 FAB。 */
@Composable
private fun LibraryTypeMenu(
    state: LunoMenuState,
    onSelect: (String) -> Unit,
) {
    val grouped = remember {
        ActionCatalog.libraryDefinitions()
            .sortedBy { libraryCategoryOf(it.typeId).ordinal }
    }
    LunoDropdownMenu(state = state) {
        grouped.forEach { def ->
            LunoDropdownMenuItem(
                text = def.name,
                leadingIcon = { Icon(def.icon.vector, contentDescription = null) },
                onClick = { onSelect(def.typeId) },
            )
        }
    }
}
