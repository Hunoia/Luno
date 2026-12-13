package hunoia.luno.picker

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.Intent.ShortcutIconResource
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aaron.compose.component.UDFComponent
import com.aaron.compose.component.UiBaseEvent
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.bridge.launcher.LauncherInfo
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.GridPanelGeometry
import hunoia.luno.config.model.records.HabitWidgetParams
import hunoia.luno.config.model.records.TrendWidgetParams
import hunoia.luno.core.Paths
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.facade.PERMISSION_GET_INSTALLED_APPS
import hunoia.luno.gridpanel.geometry.gridPanelVisibleRows
import hunoia.luno.gridpanel.internal.InternalWidgetIds
import hunoia.luno.gridpanel.widget.PanelAppWidgetHost
import hunoia.luno.gridpanel.widget.WidgetProviderGroup
import hunoia.luno.gridpanel.widget.WidgetSpan
import hunoia.luno.gridpanel.widget.loadWidgetProviderGroups
import hunoia.luno.gridpanel.widget.widgetSpanFor
import hunoia.luno.picker.R
import hunoia.luno.quickaccess.search.QuickLaunchFacade
import hunoia.luno.records.domain.HabitCenter
import hunoia.luno.records.domain.TrendCenter
import hunoia.luno.records.habit.HabitPickerDialog
import hunoia.luno.records.trend.TrendPickerDialog
import hunoia.luno.ui.component.SystemAppsMenuButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.permission.rememberPermissionState
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.rememberAppHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import hunoia.luno.core.LunoLog as Log

/** 已分配 id、等着某个 Activity 回话的小部件。 */
private class PendingWidget(
    val appWidgetId: Int,
    val provider: String,
    val span: WidgetSpan,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSelectContent(
    onDismissRequest: () -> Unit,
    actionSelect: ActionSelect,
    vm: ActionSelectVM = viewModel(
        key = "action_select_${actionSelect.gestureButtonId}_${actionSelect.slot}_${actionSelect.triggerType}_${actionSelect.subGestureId}_${actionSelect.globalGestureTriggerId}_${actionSelect.actionPanelId}_${actionSelect.gridPanelId}",
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ActionSelectVM(actionSelect) as T
            }
        },
    ),
) {
    UDFComponent(
        component = vm.udfComponent,
        onEvent = { },
        onBaseEvent = { baseEvent ->
            when (baseEvent) {
                is UiBaseEvent.Finish -> {
                    onDismissRequest()
                    true
                }

                is UiBaseEvent.ResToast -> {
                    showToast(baseEvent.res)
                    true
                }

                is UiBaseEvent.StringToast -> {
                    showToast(baseEvent.text)
                    true
                }

                else -> false
            }
        },
    ) { uiState ->
        val coroutineScope = rememberCoroutineScope()

        // 多选模式下返回键先退出多选（不提交），再按才收页；搜索框展开时由底栏 BackHandler 先收搜索。
        BackHandler(enabled = uiState.selectedRecord.multiSelect) { vm.toggleMultiSelect() }

        // 习惯部件（历史 / 热力图）选择：指定目标习惯后落盘（params 见 architecture §9.2）。
        var pendingHabitWidgetId by remember { mutableStateOf<String?>(null) }
        val habitConfig by HabitCenter.habitConfig
            .collectAsStateWithLifecycle(initialValue = HabitCenter.latestHabitConfig())
        // 趋势部件选择：指定目标指标后落盘（params 同上）。
        var pendingTrendWidgetId by remember { mutableStateOf<String?>(null) }
        val trendConfig by TrendCenter.trendConfig
            .collectAsStateWithLifecycle(initialValue = TrendCenter.latestTrendConfig())
        // 当前 chip 提升到宿主：顶栏才能按「应用tab」显示系统应用开关。
        var selectedType by rememberSaveable { mutableStateOf<String?>(null) }

        // 内容是自带 weight(1f) 的嵌套列表，内容容器自拼（Scaffold/TopBar/backdrop 由模板提供）
        LunoPage(
            title = uiState.title,
            onBack = onDismissRequest,
            actions = {
                // 应用tab：系统应用两类开关（页内内存开关，默认关、不记忆）。
                if (selectedType == TYPE_APP) {
                    SystemAppsMenuButton(
                        showUILess = uiState.systemVisibility.showUILess,
                        showNoEntry = uiState.systemVisibility.showNoEntry,
                        onShowUILessChange = { enabled ->
                            vm.setSystemVisibility(
                                uiState.systemVisibility.copy(showUILess = enabled),
                            )
                        },
                        onShowNoEntryChange = { enabled ->
                            vm.setSystemVisibility(
                                uiState.systemVisibility.copy(showNoEntry = enabled),
                            )
                        },
                    )
                }
                // 仅可多选调用方（动作面板 / 网格面板加项）显示。非多选=入口图标；
                // 多选=清空 × + 已选数纯数字（点数字=提交）。
                if (actionSelect.supportsMultiSelect) {
                    val submitDescription = stringResource(
                        R.string.action_select_submit_cd,
                        uiState.selectedRecord.size,
                    )
                    if (uiState.selectedRecord.multiSelect) {
                        IconButton(onClick = vm::clearSelection) {
                            Icon(
                                imageVector = LunoIcons.Close.vector,
                                contentDescription = stringResource(R.string.action_select_clear_cd),
                            )
                        }
                        IconButton(
                            onClick = vm::confirmMultiSelect,
                            modifier = Modifier.semantics {
                                contentDescription = submitDescription
                            },
                        ) {
                            Text(
                                text = "${uiState.selectedRecord.size}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    } else {
                        IconButton(onClick = vm::toggleMultiSelect) {
                            Icon(
                                imageVector = LunoIcons.Checklist.vector,
                                contentDescription = stringResource(R.string.action_select_multi_cd),
                            )
                        }
                    }
                }
            },
            dialogs = {
                // 习惯部件：选目标习惯后把 habitId 写进 Kind.Internal.params（architecture §9.2）。
                // 选中后不在这里卸弹层：由 HabitPickerDialog 播完退场再回调 onDismiss，
                // 同步置空会把退场动画跳过（退化为瞬时消失）。
                val pending = pendingHabitWidgetId
                if (pending != null) {
                    HabitPickerDialog(
                        habits = habitConfig.habits,
                        onSelect = { habit ->
                            vm.commitInternalWidget(
                                pending,
                                JsonSerializer.encodeToString(HabitWidgetParams(habit.id)),
                            )
                        },
                        onDismiss = { pendingHabitWidgetId = null },
                    )
                }
                val pendingTrend = pendingTrendWidgetId
                if (pendingTrend != null) {
                    TrendPickerDialog(
                        metrics = trendConfig.metrics,
                        onSelect = { metric ->
                            vm.commitInternalWidget(
                                pendingTrend,
                                JsonSerializer.encodeToString(TrendWidgetParams(metric.id)),
                            )
                        },
                        onDismiss = { pendingTrendWidgetId = null },
                    )
                }
            },
        ) {
            raw { env ->
                val topPadding = env.topPadding
                val hazeState = env.hazeState ?: hunoia.luno.ui.theme.rememberAppHazeState()
                Column(modifier = Modifier.fillMaxSize()) {
                    val context = LocalContext.current
                    val resources = LocalResources.current
                    val permissionState = rememberPermissionState(PERMISSION_GET_INSTALLED_APPS)
                    // 首次进入与授权状态变化都重扫：先清进程级缓存（AppQuery / 应用清单 /
                    // 搜索索引），否则刚授权仍会读到缓存下来的空表；撤销后同样重扫成空表。
                    LaunchedEffect(permissionState.isGranted) {
                        QuickLaunchFacade.invalidateAppListCaches(context)
                        vm.updateAppInfos()
                        vm.updateShortcutInfos()
                    }
                    var currentLauncherInfo: LauncherInfo? by remember { mutableStateOf(null) }
                    val shortcutLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                        coroutineScope.launch {
                            val launcherInfo = currentLauncherInfo
                            if (result.resultCode == Activity.RESULT_OK && launcherInfo != null) {
                                val bitmap = result.data?.getParcelableExtra(shortcutIconExtraKey(), Bitmap::class.java)
                                val shortcutIconRes = result.data?.getParcelableExtra(shortcutIconResourceExtraKey(), ShortcutIconResource::class.java)
                                val intent = result.data?.getParcelableExtra(shortcutIntentExtraKey(), Intent::class.java)?.toUri(Intent.URI_INTENT_SCHEME)
                                val label = result.data?.getStringExtra(shortcutNameExtraKey()).orEmpty()
                                if (intent == null) {
                                    // 部分创建器只返回名称/图标，不返回启动 Intent；
                                    // 落库成空 intents 的快捷方式只会在点击时报“参数无效”。
                                    Log.w("ActionSelect", "shortcut creator returned no intent: pkg=${launcherInfo.packageName}")
                                    showToast(resources.getString(R.string.create_shortcut_failed))
                                    currentLauncherInfo = null
                                    return@launch
                                }
                                val iconRes = if (shortcutIconRes != null) {
                                    withContext(Dispatchers.IO) {
                                        QuickLaunchFacade.resolveShortcutIconResourceId(context, shortcutIconRes)
                                    }
                                } else {
                                    0
                                }
                                // 创建器返回的**位图图标**必须落盘成文件（iconPath）：
                                // iconBitmap 是 @Transient 不序列化，只存内存的话
                                // 重启/回流后 getIcon() 拿不到 → 图标空白。
                                val iconPath = bitmap?.let { bmp ->
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            val dir = File(Paths.ShortcutIcons).apply { mkdirs() }
                                            val file = File(dir, "cs_${launcherInfo.packageName}_${System.currentTimeMillis()}.png")
                                            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                            file.absolutePath
                                        }.getOrNull()
                                    }
                                }
                                Log.d(
                                    "ActionSelect",
                                    "shortcut created: pkg=${launcherInfo.packageName} label=$label " +
                                        "iconRes=$iconRes iconPath=$iconPath bitmap!=null=${bitmap != null} intent=$intent",
                                )
                                val shortcutInfo = LauncherInfo.ShortcutInfo(
                                    packageName = launcherInfo.packageName,
                                    className = launcherInfo.className,
                                    intents = listOf(intent),
                                    label = label,
                                    iconRes = iconRes,
                                    iconPath = iconPath,
                                    iconBitmap = bitmap,
                                )
                                vm.addNewShortcut(launcherInfo, shortcutInfo)
                                vm.select(shortcutInfo)
                            } else {
                                Log.w(
                                    "ActionSelect",
                                    "shortcut creator returned resultCode=${result.resultCode} " +
                                        "data=${result.data?.extras?.keySet()} launcherInfo=${launcherInfo != null}",
                                )
                            }
                            currentLauncherInfo = null
                        }
                    }

                    // ---- 桌面小部件 ----
                    // 绑定与配置都要 Activity 回结果（BIND 要用户授权，CONFIGURE 是 provider
                    // 自己的配置页），所以留在组合侧：VM 拿不到 launcher，结果也没处接。
                    // 与选择页同在 :service，和面板共用同一个 PanelAppWidgetHost 实例。
                    val gridPanelId = actionSelect.gridPanelId
                    val gridPanel = uiState.gridPanels.firstOrNull { it.id == gridPanelId }
                    // 面板还没回流（首帧）用默认网格估 span，只影响选择卡上的角标预览；
                    // 落盘时 saveGridPanelWidget 会按最新面板尺寸重新降格，不吃这里的近似。
                    val landscape = LocalConfiguration.current.orientation ==
                        android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    val gridGeo = gridPanel?.orientation(landscape)?.geometry
                    // 面板还没回流时用朝向默认几何兜底（别处不再直接引用 GridPanelDefaults 的比例档）。
                    val fallbackGeo = GridPanelGeometry.default(landscape)
                    val gridColumns = gridGeo?.columnCount ?: fallbackGeo.columnCount
                    val gridVisibleRows = gridPanelVisibleRows(
                        screenWdp = LocalConfiguration.current.screenWidthDp.toFloat(),
                        screenHdp = LocalConfiguration.current.screenHeightDp.toFloat(),
                        columns = gridColumns,
                        cardWidthFraction = gridGeo?.cardWidthFraction ?: fallbackGeo.cardWidthFraction,
                        cardHeightFraction = gridGeo?.cardHeightFraction ?: fallbackGeo.cardHeightFraction,
                    )
                    val gridRows = gridPanel?.orientation(landscape)?.effectiveGridRows(
                        actionSelect.gridPanelPageIndex,
                        gridVisibleRows,
                    ) ?: gridVisibleRows
                    var widgetGroups by remember { mutableStateOf<List<WidgetProviderGroup>>(emptyList()) }
                    LaunchedEffect(gridPanelId) {
                        if (gridPanelId.isBlank()) return@LaunchedEffect
                        widgetGroups = runCatching { loadWidgetProviderGroups(context) }
                            .onFailure { showToast(resources.getString(R.string.grid_panel_widget_pick_failed)) }
                            .getOrDefault(emptyList())
                    }

                    var pendingWidget by remember { mutableStateOf<PendingWidget?>(null) }

                    // 绑上之后：provider 声明了 configure 就先跑它的配置页，否则直接落盘。
                    fun afterBound(p: PendingWidget, configureLauncher: ManagedActivityResultLauncher<Intent, ActivityResult>) {
                        val configure = AppWidgetManager.getInstance(context)
                            .getAppWidgetInfo(p.appWidgetId)?.configure
                        if (configure == null) {
                            pendingWidget = null
                            vm.commitWidget(p.provider, p.appWidgetId, p.span.spanX, p.span.spanY)
                        } else {
                            pendingWidget = p
                            configureLauncher.launch(
                                Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                                    .setComponent(configure)
                                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, p.appWidgetId),
                            )
                        }
                    }

                    val configureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ ->
                        val p = pendingWidget
                        pendingWidget = null
                        // 配置页非 OK 也照样落盘：id 已绑上、provider 也在画，收掉反而留个死格。
                        if (p != null) vm.commitWidget(p.provider, p.appWidgetId, p.span.spanX, p.span.spanY)
                    }
                    val bindLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                        val p = pendingWidget
                        pendingWidget = null
                        when {
                            p == null -> Unit

                            // 用户拒绝授权：id 已经分配但没绑上，不回收会一直占着宿主槽位
                            result.resultCode != Activity.RESULT_OK ->
                                PanelAppWidgetHost.get().release(p.appWidgetId)

                            else -> afterBound(p, configureLauncher)
                        }
                    }
                    fun pickWidget(info: AppWidgetProviderInfo) {
                        val component = info.provider ?: return
                        val host = PanelAppWidgetHost.get()
                        val appWidgetId = host.allocateAppWidgetId()
                        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                            showToast(R.string.grid_panel_widget_pick_failed)
                            return
                        }
                        val pending = PendingWidget(
                            appWidgetId = appWidgetId,
                            provider = component.flattenToString(),
                            span = widgetSpanFor(info, gridColumns, gridRows),
                        )
                        if (AppWidgetManager.getInstance(context)
                                .bindAppWidgetIdIfAllowed(appWidgetId, component)
                        ) {
                            afterBound(pending, configureLauncher)
                        } else {
                            // 宿主不能自绑（非桌面宿主常态）：走系统授权对话框
                            pendingWidget = pending
                            bindLauncher.launch(
                                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, component),
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        ActionPage(
                            // 顶栏跟手收拢：nestedScroll 挂在列表祖先上（同 LunoPageList），
                            // 内容从顶栏底下穿过、模糊层才有东西可糊。
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    env.nestedScrollConnection
                                        ?.let { Modifier.nestedScroll(it) }
                                        ?: Modifier,
                                ),
                            // 行组件统一贴边，左右 gutter 由列表容器提供；
                            // 底部留白不平：悬浮底栏的高度由 ActionPage 实测后自己补。
                            contentPadding = PaddingValues(
                                start = PageGutter,
                                end = PageGutter,
                                top = topPadding,
                            ),
                            actions = uiState.actions,
                            actionLibraryEntries = uiState.actionLibraryEntries,
                            actionPanels = uiState.actionPanels,
                            gridPanels = uiState.gridPanels,
                            subGestures = uiState.subGestures,
                            appInfos = uiState.apps,
                            createShortcuts = uiState.createShortcuts,
                            launchShortcuts = uiState.launchShortcuts,
                            selectedRecord = uiState.selectedRecord,
                            permissionState = permissionState,
                            hazeState = hazeState,
                            env = env,
                            // 底栏只承载 chip 与搜索；点一行仍即存即返回，没有完成键、没有多选中间态。
                            onSelect = { action -> vm.select(action) },
                            onUpdateAction = { old, new -> vm.updateActionParams(old, new) },
                            onSelectLibraryEntry = { entry -> vm.select(entry) },
                            onSelectApp = { appInfo -> vm.select(appInfo) },
                            onSelectShortcut = { shortcutInfo -> vm.select(shortcutInfo) },
                            onAppLongClick = { appInfo -> vm.toggleMiniWindow(appInfo) },
                            onShortcutClick = { launcherInfo ->
                                try {
                                    currentLauncherInfo = launcherInfo
                                    // 必须带 ACTION_CREATE_SHORTCUT：创建器是按这个 action
                                    // 查出来的（AppQuery），裸包名启动会被创建器视为非法
                                    // 调用，直接 finish 取消（实测 150ms 返回 resultCode=0）。
                                    shortcutLauncher.launch(
                                        Intent(Intent.ACTION_CREATE_SHORTCUT).apply {
                                            setClassName(launcherInfo.packageName, launcherInfo.className)
                                        },
                                    )
                                } catch (e: Exception) {
                                    // 用户侧只是点击没反应；记下是哪个创建器起不来。
                                    Log.w("ActionSelect", "shortcut creator launch failed: pkg=${launcherInfo.packageName}", e)
                                    currentLauncherInfo = null
                                }
                            },
                            showWidgetChip = gridPanelId.isNotBlank(),
                            widgetGroups = widgetGroups,
                            widgetSpanOf = { info -> widgetSpanFor(info, gridColumns, gridRows) },
                            onSelectWidget = ::pickWidget,
                            onSelectInternalWidget = { id ->
                                if (id == InternalWidgetIds.HABIT_HISTORY ||
                                    id == InternalWidgetIds.HABIT_HEATMAP
                                ) {
                                    pendingHabitWidgetId = id
                                } else if (id == InternalWidgetIds.TREND) {
                                    pendingTrendWidgetId = id
                                } else {
                                    vm.commitInternalWidget(id)
                                }
                            },
                            selectedType = selectedType,
                            onSelectedTypeChange = { selectedType = it },
                        )
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun shortcutIconExtraKey(): String = Intent.EXTRA_SHORTCUT_ICON

@Suppress("DEPRECATION")
private fun shortcutIconResourceExtraKey(): String = Intent.EXTRA_SHORTCUT_ICON_RESOURCE

@Suppress("DEPRECATION")
private fun shortcutIntentExtraKey(): String = Intent.EXTRA_SHORTCUT_INTENT

@Suppress("DEPRECATION")
private fun shortcutNameExtraKey(): String = Intent.EXTRA_SHORTCUT_NAME
