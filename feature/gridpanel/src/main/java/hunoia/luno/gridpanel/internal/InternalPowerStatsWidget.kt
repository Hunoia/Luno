package hunoia.luno.gridpanel.internal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import coil3.imageLoader
import hunoia.luno.bridge.system.AppIcons
import hunoia.luno.bridge.system.BatteryPower
import hunoia.luno.bridge.system.BatteryPowerReader
import hunoia.luno.bridge.system.BatteryStatsReader
import hunoia.luno.bridge.system.UsageEventPoint
import hunoia.luno.bridge.system.UsageForegroundEntry
import hunoia.luno.bridge.system.UsageStatsPowerReader
import hunoia.luno.bridge.system.UsageTimelineReader
import hunoia.luno.bridge.system.foldUsageEvents
import hunoia.luno.config.model.system.BatteryHistory
import hunoia.luno.config.model.system.BatteryPowerStatus
import hunoia.luno.config.model.system.BatterySample
import hunoia.luno.config.model.system.ChargeSession
import hunoia.luno.config.model.system.estimateScreenOnRemainingHours
import hunoia.luno.core.domain.DispatchOrigin
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.domain.BatteryHistoryCenter
import hunoia.luno.gridpanel.geometry.ItemCorner
import hunoia.luno.gridpanel.ui.gridPanelOnCardColor
import hunoia.luno.runtime.surface.SurfaceDispatch
import hunoia.luno.shizuku.ShizukuManager
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberAppDrawable
import hunoia.luno.ui.theme.containerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import hunoia.luno.bridge.ui.showActionToastLong as showToastLong

/**
 * 应用耗电统计部件 / 单功能整页面板：本次充电以来各应用耗电排行 + 前后台拆分 +
 * 整机组件构成 + 带时段活跃应用的设备电量曲线。
 *
 * 数据来源与口径（UI 必须如实反映，不能把估算伪装成实测）：
 *  - **系统统计**：有 Shizuku 时读 `dumpsys batterystats --charged` 的耗电段。这是框架按功耗
 *    模型算出来的值（`Computed drain` 本身与 `actual drain` 允许有区间差），但它与设置里的
 *    电池页同源，因此徽标写「系统统计」，并展示 mAh。
 *  - **估算**：没有 Shizuku 但有「使用情况访问」时，用前台时长 × 经验系数换算。这条路径
 *    没有能量计量，只回答「谁在前台待得久」，因此只展示相对占比，不展示 mAh / 总计。
 *  - **有 Shizuku 但缺使用情况访问**：统计照常，曲线时段图标读不到前台事件——顶部提示
 *    「使用情况访问未开启」并给「去开启」，不能静默少一块内容。
 *  - 两者都没有：显示授权提示行，不出任何数字。
 *
 * 曲线口径：
 *  - 曲线画设备电量，充电段换色；时段列里的图标是**整段耗电 top 候选里、在该时段前台 /
 *    前台服务活跃**的应用。Android 不提供分桶 mAh，所以不写「该时段耗电」。
 *  - 时间范围只有 24 小时 / 自上次充电（应用观测到的放电会话）；会话缺失时回退 24h 并标注。
 *
 * 预计可用口径：
 *  - 只给「持续亮屏到关机」时长：用会话内**亮屏且放电**的样本算 %/h 速率，样本不足显示「—」，
 *    不拿整段平均冒充亮屏。亮 / 灭屏边界样本由 `:service` 的 `BatteryHistoryRecorder` 采集。
 *
 * 刷新节奏：dump 5 分钟；瞬时功率 5s（仅摘要可见时）；使用事件 15 分钟缓存；电量曲线由
 * `:service` 的电池广播写入，部件只读。**绝不秒级 dump**——一次 dump 要几百毫秒到几秒，
 * 秒级刷新会白烧电，也违背这个部件本身的意义。
 */

/** dump 刷新间隔：5 分钟。耗电统计是累计量，不需要更密。 */
private const val RefreshIntervalMs = 300_000L

/** 估算路径在会话未知时回退的统计窗口：24 小时。 */
private const val PowerEstimateFallbackMs = 24L * 60 * 60 * 1000

/** 瞬时功率刷新间隔：5s。 */
private const val PowerRefreshMs = 5_000L

/** 使用事件缓存：15 分钟。曲线不需要 5 分钟级别的前台变化。 */
private const val UsageRefreshMs = 15L * 60 * 1000

/** 分钟 tick 的对齐基准：下一分钟的毫秒数。 */
private const val NextMinuteMs = 60_000L

/** 曲线时段候选：整段耗电前 N 个应用，避免加载几百个图标。 */
private const val CandidateLimit = 12

/** 组件条形图最多显示几项。 */
private const val ComponentLimit = 6

/** 行高 / 图标尺寸与资源监控部件同口径（ui-guidelines §1.6 例外②）。 */
private val PowerIconSize = 18.dp

/** 右侧数值列的固定宽：等宽右对齐，数值变化时不左右跳。 */
private val PowerMahColW = 62.dp
private val PowerPctColW = 34.dp
private val PowerTimeColW = 54.dp

/** 数据来源，决定表头徽标文案与数字口径。 */
private enum class PowerSource { MEASURED, ESTIMATED, NONE }

@Composable
internal fun PowerStatsCell(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    params: String? = null,
    onUpdateParams: ((String) -> Unit)? = null,
    isGridItem: Boolean = true,
) {
    val context = LocalContext.current
    val onCard = gridPanelOnCardColor
    val accent = MaterialTheme.colorScheme.primary
    val chargingColor = MaterialTheme.colorScheme.tertiary
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从系统「使用情况访问」页回来要重查：授权提示不能一直挂着，也不能等 5 分钟 dump 轮询。
    val resumeTick = rememberResumeTick()

    val status by ShizukuManager.statusFlow.collectAsState()
    val privileged = status.isReady
    val dumpReader = remember { BatteryStatsReader() }
    val usageReader = remember { UsageStatsPowerReader(context.applicationContext) }
    val timelineReader = remember { UsageTimelineReader(context.applicationContext) }
    val powerReader = remember { BatteryPowerReader(context.applicationContext) }
    val powerManager = remember { context.applicationContext.getSystemService(PowerManager::class.java) }
    val packageCache = remember { PowerPackageCache(context.applicationContext) }

    val history by BatteryHistoryCenter.batteryHistory.collectAsState(initial = BatteryHistory())
    // 旧版本没有持久化会话：从已有采样反推最近一段放电，避免升级后「自上次充电」一直不可用。
    // 只有 history 变化时才重算：功率 5s 轮询会带动本组件重组，逐帧扫 7 天采样是白烧。
    val session = remember(history) { history.session ?: history.derivedSession() }

    val stored = remember(params) { parsePowerStatsParams(params) }
    var sort by remember(stored) { mutableStateOf(PowerSort.of(stored.sort)) }
    var includeSystem by remember(stored) { mutableStateOf(stored.includeSystem) }
    var range by remember(stored) { mutableStateOf(PowerRange.of(stored.chartRange)) }
    var breakdownExpanded by remember(stored) { mutableStateOf(stored.breakdownExpanded) }

    var source by remember { mutableStateOf(PowerSource.NONE) }
    var rows by remember { mutableStateOf(emptyList<PowerRow>()) }
    var components by remember { mutableStateOf(emptyList<PowerComponent>()) }
    var split by remember { mutableStateOf(PowerSplit()) }
    var totalMah by remember { mutableFloatStateOf(0f) }
    var capacityMah by remember { mutableFloatStateOf(0f) }
    var loaded by remember { mutableStateOf(false) }
    var usageAccess by remember { mutableStateOf(runCatching { usageReader.hasUsageAccess() }.getOrDefault(false)) }
    var batteryPower by remember { mutableStateOf<BatteryPower?>(null) }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var usageEvents by remember { mutableStateOf(emptyList<UsageEventPoint>()) }
    // usage 事件加载时刻：折叠区间只在这里刷新，避免每分钟对同一批事件重排重折。
    var usageLoadedAt by remember { mutableLongStateOf(0L) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val orderState = remember { PowerOrderState() }

    fun persist(
        nextSort: PowerSort = sort,
        nextIncludeSystem: Boolean = includeSystem,
        nextRange: PowerRange = range,
        nextBreakdown: Boolean = breakdownExpanded,
    ) {
        onUpdateParams?.invoke(
            encodePowerStatsParams(nextSort, nextIncludeSystem, nextRange, nextBreakdown),
        )
    }

    // 装机 / 卸载 / 更新后包名与标签会变；缓存里只存命中项，收到广播整体作废。
    val appContext = context.applicationContext
    DisposableEffect(appContext) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                packageCache.clear()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val registered = runCatching {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        }.isSuccess
        onDispose {
            if (registered) runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    // 回前台先重查 appop：只等快照循环的话，授权提示要挂到下一次 5 分钟刷新。
    LaunchedEffect(resumeTick) {
        val granted = runCatching { usageReader.hasUsageAccess() }.getOrDefault(usageAccess)
        if (granted != usageAccess) usageAccess = granted
    }

    // dump 循环：5 分钟一次；授权变化 / 返回前台 / 会话变化会重启，但不清空旧快照。
    var lastPrivileged by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(privileged, lifecycleOwner, resumeTick, session?.startedAtMillis) {
        if (lastPrivileged != privileged) {
            loaded = false
            lastPrivileged = privileged
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val snapshot = withContext(Dispatchers.IO) {
                    loadPowerSnapshot(dumpReader, usageReader, packageCache, session)
                }
                source = snapshot.source
                usageAccess = snapshot.usageAccess
                rows = snapshot.rows
                components = snapshot.components
                split = snapshot.split
                totalMah = snapshot.totalMah
                capacityMah = snapshot.capacityMah
                loaded = true
                delay(RefreshIntervalMs)
            }
        }
    }

    // 分钟对齐的 tick：曲线窗口会右滑，预计可用也会随时间变。
    // 必须**对齐到整分钟**：从启动时刻起算的 `delay(60_000)` 会让曲线右端每 60s 抖 0–59s。
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = System.currentTimeMillis()
                nowMillis = now
                delay(NextMinuteMs - now % NextMinuteMs)
            }
        }
    }

    // 使用事件：跟范围 / 会话起点 / 手动刷新绑定；15 分钟一次，回前台立即重取。
    LaunchedEffect(
        source,
        usageAccess,
        range,
        session?.startedAtMillis,
        lifecycleOwner,
    ) {
        if (!usageAccess || source == PowerSource.NONE) {
            usageEvents = emptyList()
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = System.currentTimeMillis()
                val effective = if (range == PowerRange.SESSION && session == null) PowerRange.H24 else range
                val start = effective.startMillis(now, session).coerceAtMost(now - 60_000L)
                val events = withContext(Dispatchers.IO) {
                    runCatching { timelineReader.readEvents(start, now) }.getOrDefault(emptyList())
                }
                usageEvents = events
                usageLoadedAt = now
                delay(UsageRefreshMs)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(containerShape(ItemCorner))
            .padding(WidgetInnerPadding),
    ) {
        val panelWidth = maxWidth
        val panelHeight = maxHeight
        val metrics = powerPanelMetrics(panelWidth, panelHeight, isGridItem)
        val measured = source == PowerSource.MEASURED
        val visibleRows = remember(rows, includeSystem) {
            if (includeSystem) rows else rows.filterNot { it.isSystem }
        }
        val sortedRows = remember(visibleRows, sort) {
            sortPowerRows(visibleRows, sort, orderState.order)
        }
        SideEffect {
            if (sortedRows.isNotEmpty()) {
                orderState.order = sortedRows.withIndex().associate { it.value.stableKey to it.index }
            }
        }

        // 摘要 / 标题预计可见时才轮询功率；授权提示态没有可显示的数字，不跑。
        if (source != PowerSource.NONE && (metrics.showSummary || metrics.showEstimateInHeader)) {
            LaunchedEffect(lifecycleOwner) {
                lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    var lastLevel = Int.MIN_VALUE
                    var lastStatus: BatteryPowerStatus? = null
                    while (true) {
                        val reading = withContext(Dispatchers.IO) { powerReader.read() }
                        batteryPower = reading
                        if (reading != null && reading.levelPct >= 0 &&
                            (reading.status != lastStatus || reading.levelPct != lastLevel)
                        ) {
                            lastLevel = reading.levelPct
                            lastStatus = reading.status
                            runCatching {
                                BatteryHistoryCenter.record(
                                    BatterySample(
                                        atMillis = System.currentTimeMillis(),
                                        levelPct = reading.levelPct,
                                        status = reading.status,
                                        powerMw = reading.powerMw,
                                        screenOn = runCatching { powerManager?.isInteractive }.getOrNull(),
                                    ),
                                )
                            }
                        }
                        delay(PowerRefreshMs)
                    }
                }
            }
        }

        val shownSum = remember(visibleRows) {
            visibleRows.sumOf { it.powerMah.toDouble() }.toFloat()
        }
        val otherMah = if (measured) (totalMah - shownSum).coerceAtLeast(0f) else 0f
        val showOther = otherMah > 0.01f
        val otherLabel = stringResource(
            if (includeSystem) R.string.grid_panel_power_other_only else R.string.grid_panel_power_other,
        )

        val sourceLabel = when (source) {
            PowerSource.MEASURED -> stringResource(R.string.grid_panel_power_source_measured)
            PowerSource.ESTIMATED -> stringResource(R.string.grid_panel_power_source_estimated)
            PowerSource.NONE -> null
        }

        val sessionKnown = session != null &&
            session.startLevelPct in 1..100 &&
            session.startedAtMillis in 1..nowMillis
        val effectiveRange = if (range == PowerRange.SESSION && !sessionKnown) PowerRange.H24 else range
        val rawRangeStart = effectiveRange.startMillis(nowMillis, session)
        // 24h 窗口至少给 1 分钟，避免刚打开时 0 宽度；自上次充电按真实起点，不往前借时间。
        val rangeStart = if (effectiveRange == PowerRange.H24) {
            rawRangeStart.coerceAtMost(nowMillis - 60_000L)
        } else {
            rawRangeStart
        }
        val rangeLabel = stringResource(
            if (effectiveRange == PowerRange.H24) {
                R.string.grid_panel_power_range_24h
            } else {
                R.string.grid_panel_power_range_session
            },
        )
        val sessionUnknown = range == PowerRange.SESSION && !sessionKnown

        val points = remember(history.samples, rangeStart, nowMillis) {
            if (rangeStart >= nowMillis) {
                emptyList()
            } else {
                history.samples.asSequence()
                    .filter { it.atMillis in rangeStart..nowMillis }
                    .map {
                        PowerTimelinePoint(
                            atMillis = it.atMillis,
                            levelPct = it.levelPct,
                            charging = it.status == BatteryPowerStatus.CHARGING ||
                                it.status == BatteryPowerStatus.FULL,
                        )
                    }
                    .toList()
            }
        }
        // 折叠只在 usage 事件刷新时做一次（见 usageLoadedAt），每分钟只重建桶，不重折事件。
        val intervals = remember(usageEvents, usageLoadedAt) {
            if (usageEvents.isEmpty() || usageLoadedAt <= 0L) {
                emptyList()
            } else {
                foldUsageEvents(usageEvents, 0L, usageLoadedAt)
            }
        }
        val bucketWindows = remember(rangeStart, nowMillis, metrics.chartColumns) {
            if (metrics.chartColumns <= 0) {
                emptyList()
            } else {
                powerBucketWindows(
                    rangeStart = rangeStart,
                    rangeEnd = nowMillis,
                    bucketMs = powerBucketDuration(nowMillis - rangeStart, metrics.chartColumns),
                )
            }
        }
        val buckets = remember(
            visibleRows,
            intervals,
            bucketWindows,
            metrics.iconsPerColumn,
            source,
        ) {
            if (source == PowerSource.NONE) {
                emptyList()
            } else {
                // 候选必须按耗电排，和列表当前是「按名称」还是「按耗电」无关。
                val candidates = visibleRows
                    .asSequence()
                    .filter { it.packageName.isNotBlank() }
                    .sortedByDescending { it.powerMah }
                    .take(CandidateLimit)
                    .toList()
                buildPowerTimelineBuckets(
                    windows = bucketWindows,
                    candidates = candidates,
                    intervals = intervals,
                    maxAppsPerBucket = metrics.iconsPerColumn,
                )
            }
        }

        val liveLevel = batteryPower?.levelPct?.takeIf { it >= 0 } ?: history.latest?.levelPct ?: -1
        val liveStatus = batteryPower?.status ?: history.latest?.status ?: BatteryPowerStatus.UNKNOWN
        val estimateSession = session.takeIf { sessionKnown }
        val remainingHours = remember(history.samples, estimateSession, liveLevel, liveStatus, nowMillis) {
            estimateScreenOnRemainingHours(
                samples = history.samples,
                session = estimateSession,
                currentLevelPct = liveLevel,
                nowMillis = nowMillis,
                status = liveStatus,
            )
        }
        val remainingText = formatRemainingHours(remainingHours)
        // 亮屏预估只在「放电 + 会话已知」时有意义；样本还不够时显式给「—」，不静默消失。
        val screenEstimateShown = estimateSession != null &&
            liveStatus == BatteryPowerStatus.DISCHARGING &&
            liveLevel in 0..100
        val estimateLabel = if (screenEstimateShown) {
            stringResource(R.string.grid_panel_power_remaining, remainingText ?: "—")
        } else {
            null
        }
        val sessionDurationText = if (sessionKnown) {
            formatRemainingHours((nowMillis - session.startedAtMillis) / 3_600_000f)
        } else {
            null
        }
        // 充电中不显示「自上次充电」时长：那段时间包含充电本身，读起来会误导。
        val sessionLabel = sessionDurationText
            ?.takeIf { liveStatus == BatteryPowerStatus.DISCHARGING }
            ?.let { stringResource(R.string.grid_panel_power_session, it) }
        val sessionNote = if (sessionUnknown) {
            stringResource(R.string.grid_panel_power_session_unknown)
        } else {
            null
        }

        val totalText = if (measured && totalMah > 0f) formatMah(totalMah) else null
        val capacityText = if (measured && capacityMah > 0f && totalText != null) {
            stringResource(R.string.grid_panel_power_capacity, totalText, formatMah(capacityMah))
        } else {
            null
        }
        val powerText = powerSummaryText(batteryPower)
        // 两个数据源都没有 → 源头提示；有系统统计但缺 usage → 只提示曲线图标这一项。
        val permissionHint = if (!loaded) {
            PowerPermissionHint.NONE
        } else {
            powerPermissionHint(
                sourceAvailable = source != PowerSource.NONE,
                usageAccess = usageAccess,
            )
        }
        val usageMissingText = stringResource(R.string.grid_panel_power_usage_missing)
        val summaryDesc = when (permissionHint) {
            PowerPermissionHint.NONE -> if (loaded) {
                androidx.compose.ui.res.pluralStringResource(R.plurals.grid_panel_power_desc, sortedRows.size, totalText ?: "—", sortedRows.size)
            } else {
                stringResource(R.string.grid_panel_power_title)
            }

            PowerPermissionHint.NEED_SOURCE -> stringResource(R.string.grid_panel_power_need_source)

            PowerPermissionHint.NEED_USAGE ->
                androidx.compose.ui.res.pluralStringResource(R.plurals.grid_panel_power_desc, sortedRows.size, totalText ?: "—", sortedRows.size) +
                    "；" + usageMissingText
        }

        // 摘要按「不可拆的整体」排，放不下由 FlowRow 换行；不在这里预判行数。
        val totalLabel = totalText?.let { stringResource(R.string.grid_panel_power_total, it) }
        val summaryItems = buildList {
            add(powerText to 0.9f)
            totalLabel?.let { add(it to 0.72f) }
            if (metrics.showCapacity) capacityText?.let { add(it to 0.62f) }
            sessionLabel?.let { add(it to 0.62f) }
            estimateLabel?.let { add(it to 0.72f) }
        }

        val maxComponent = components.maxOfOrNull { it.powerMah } ?: 0f
        val componentBars = components
            .filter { it.powerMah > 0f }
            .sortedByDescending { it.powerMah }
            .take(ComponentLimit)
            .map { component ->
                PowerComponentBar(
                    label = componentLabel(context, component.name),
                    fraction = if (maxComponent > 0f) component.powerMah / maxComponent else 0f,
                    valueText = formatMah(component.powerMah),
                    color = accent,
                )
            }

        val usageSettings = {
            openUsageAccessSettings(context)
            Unit
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = summaryDesc },
            verticalArrangement = Arrangement.spacedBy(PowerSectionGap),
        ) {
            PowerHeader(
                label = powerHeaderLabel(
                    source = sourceLabel.takeIf { metrics.showSource },
                    range = if (metrics.showRangeLabel) rangeLabel else "",
                ),
                note = sessionNote.takeIf { panelWidth >= 240.dp },
                estimateText = estimateLabel.takeIf { metrics.showEstimateInHeader },
                rangeStateLabel = rangeLabel,
                onCard = onCard,
                accent = accent,
                enabled = enabled,
                sort = sort,
                includeSystem = includeSystem,
                range = range,
                onSort = { next ->
                    sort = next
                    persist(nextSort = next)
                },
                onToggleSystem = {
                    includeSystem = !includeSystem
                    persist(nextIncludeSystem = includeSystem)
                },
                onRange = { next ->
                    range = next
                    persist(nextRange = next)
                },
            )

            val scrollState = rememberScrollState()
            val flingGate = remember(scrollState) { PanelFlingGate { scrollState.maxValue > 0 } }
            // 范围 / 排序 / 含系统应用都会改变内容长度：换筛选后回到顶部，不然会停在半路。
            LaunchedEffect(range, sort, includeSystem) { scrollState.scrollTo(0) }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // 编辑态把纵向滚动让给层根拖拽；非编辑态只拦惯性。
                    .nestedScroll(flingGate)
                    .then(if (enabled) Modifier.scrollFade(scrollState) else Modifier)
                    .then(if (enabled) Modifier.verticalScroll(scrollState) else Modifier),
                verticalArrangement = Arrangement.spacedBy(PowerSectionGap),
            ) {
                when {
                    // 首帧还在等第一次 dump：不先闪一下「暂无数据」/ 授权提示。
                    !loaded -> Unit

                    permissionHint == PowerPermissionHint.NEED_SOURCE -> GrantHint(
                        enabled = enabled,
                        accent = accent,
                        onCard = onCard,
                        onRequestShizuku = { scope.launch { ShizukuManager.requestPermission() } },
                        onOpenUsageAccess = usageSettings,
                    )

                    else -> {
                        if (metrics.showSummary) {
                            PowerSummary(items = summaryItems, onCard = onCard)
                        }

                        PowerTimelineChart(
                            points = points,
                            buckets = buckets,
                            rangeStart = rangeStart,
                            rangeEnd = nowMillis,
                            iconSize = metrics.iconSize,
                            lineWidth = metrics.lineWidth,
                            showAxisLabels = metrics.showAxisLabels,
                            showGridLines = metrics.showGridLines,
                            onCard = onCard,
                            accent = accent,
                            chargingColor = chargingColor,
                            emptyText = stringResource(R.string.grid_panel_power_no_history),
                            contentDescription = stringResource(
                                R.string.grid_panel_power_chart_desc,
                                rangeLabel,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(metrics.chartHeight),
                        )

                        // 放在曲线下方：提示说的是「时段图标」缺失，紧挨着缺失的位置。
                        // 窄格（chartColumns == 0）本来就不画图标，不提示，免得把曲线顶出视口。
                        if (permissionHint == PowerPermissionHint.NEED_USAGE && metrics.chartColumns > 0) {
                            UsageGrantHint(
                                enabled = enabled,
                                accent = accent,
                                onCard = onCard,
                                onOpenUsageAccess = usageSettings,
                            )
                        }

                        if (metrics.showBreakdown && measured &&
                            (componentBars.isNotEmpty() || !split.isEmpty)
                        ) {
                            PowerBreakdownSection(
                                expanded = breakdownExpanded,
                                onToggle = {
                                    breakdownExpanded = !breakdownExpanded
                                    persist(nextBreakdown = breakdownExpanded)
                                },
                                componentBars = componentBars,
                                split = split,
                                colors = listOf(
                                    accent,
                                    MaterialTheme.colorScheme.tertiary,
                                    MaterialTheme.colorScheme.secondary,
                                    onCard.copy(alpha = 0.45f),
                                ),
                                onCard = onCard,
                                enabled = enabled,
                            )
                        }

                        if (sortedRows.isEmpty() && !showOther) {
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = PowerRowHeight),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.grid_panel_power_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = onCard.copy(alpha = 0.5f),
                                )
                            }
                        } else {
                            sortedRows.forEach { row ->
                                PowerAppRow(
                                    row = row,
                                    measured = measured,
                                    showBar = metrics.fullPage,
                                    showTime = metrics.showTime,
                                    showMah = metrics.showMah,
                                    showPct = metrics.showPct,
                                    accent = accent,
                                    onCard = onCard,
                                    enabled = enabled,
                                    expanded = expandedKey == row.stableKey,
                                    onToggle = {
                                        expandedKey = if (expandedKey == row.stableKey) null else row.stableKey
                                    },
                                    onOpenDetails = {
                                        SurfaceDispatch.dispatch(
                                            action = StoredAction.of(
                                                "app.details",
                                                "packageName" to row.packageName,
                                                "userId" to row.userId.toString(),
                                            ),
                                            origin = DispatchOrigin.PANEL,
                                        )
                                    },
                                )
                            }
                            if (showOther) {
                                PowerAppRow(
                                    row = PowerRow(
                                        uid = -1,
                                        stableKey = "other",
                                        userId = 0,
                                        label = otherLabel,
                                        packageName = "",
                                        isSystem = true,
                                        powerMah = otherMah,
                                        sharePct = if (totalMah > 0f) otherMah / totalMah * 100f else 0f,
                                    ),
                                    measured = measured,
                                    showBar = metrics.fullPage,
                                    showTime = metrics.showTime,
                                    showMah = metrics.showMah,
                                    showPct = metrics.showPct,
                                    accent = accent,
                                    onCard = onCard,
                                    enabled = false,
                                    expanded = false,
                                    onToggle = {},
                                    onOpenDetails = null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 底部渐隐：只在还能继续下滚时把内容尾部淡出，提示「下面还有」。
 *
 * 用 DstIn 淡出**内容本身**，而不是叠一层背景色——卡片底是模糊模糊，
 * 叠底色会留下一条和背景对不上的灰带。Offscreen 是必需的：不加会把同层的
 * 标题也一起淡掉。
 */
private fun Modifier.scrollFade(scrollState: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (!scrollState.canScrollForward) return@drawWithContent
        val fade = 10.dp.toPx().coerceAtMost(size.height / 3f)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startY = size.height - fade,
                endY = size.height,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** 一次刷新的结果包。 */
private class PowerSnapshot(
    val source: PowerSource,
    val usageAccess: Boolean,
    val rows: List<PowerRow>,
    val totalMah: Float,
    val capacityMah: Float,
    val components: List<PowerComponent>,
    val split: PowerSplit,
)

private class PowerOrderState {
    var order: Map<String, Int> = emptyMap()
}

/**
 * 加载一次快照：Shizuku 系统统计优先，失败退回 usage stats 估算，都没有则 NONE。
 *
 * 必须在 IO 线程调用。
 */
private suspend fun loadPowerSnapshot(
    dumpReader: BatteryStatsReader,
    usageReader: UsageStatsPowerReader,
    cache: PowerPackageCache,
    session: ChargeSession?,
): PowerSnapshot {
    val dump = dumpReader.readPowerSection()
    if (dump != null) {
        val parsed = parseBatteryStatsPower(dump)
        if (parsed != null) {
            // uid 分项之和可能略高于 Computed drain（框架分项存在重叠）。取两者较大值做分母，
            // 保证列表 + 「系统与其它」的占比合计回到 100%，而不是 103%。
            val entriesSum = parsed.entries.sumOf { it.powerMah.toDouble() }.toFloat()
            val denominator = maxOf(parsed.computedDrainMah, entriesSum)
            val rows = resolvePowerRows(parsed.entries, denominator, cache)
            if (rows.isNotEmpty()) {
                return PowerSnapshot(
                    source = PowerSource.MEASURED,
                    // 实测路径不显示授权提示；但曲线图标仍需要 appop 才能读前台事件。
                    usageAccess = usageReader.hasUsageAccess(),
                    rows = rows,
                    totalMah = denominator,
                    capacityMah = parsed.capacityMah,
                    components = parsed.components,
                    split = parsed.split(),
                )
            }
        }
    }

    // 降级：usage stats 前台时长估算。只用于相对占比，不产生 mAh。
    val usageAccess = usageReader.hasUsageAccess()
    if (usageAccess) {
        // 会话已知 → 用会话起点，与「自上次充电」文案一致；会话未知 → 回退 24h。
        val sinceMillis = session?.startedAtMillis
            ?: (System.currentTimeMillis() - PowerEstimateFallbackMs)
        val foreground = usageReader.readForegroundSince(sinceMillis)
        if (foreground.isNotEmpty()) {
            val estimated = foreground.map { usageReader.estimateMah(it.foregroundMs) }
            val total = estimated.sum()
            val rows = resolveEstimatedRows(foreground, estimated, total, cache)
            if (rows.isNotEmpty()) {
                return PowerSnapshot(
                    source = PowerSource.ESTIMATED,
                    usageAccess = true,
                    rows = rows,
                    totalMah = total,
                    capacityMah = 0f,
                    components = emptyList(),
                    // 估算没有能量计量，四段拆分只保留「前台」一段。
                    split = PowerSplit(fgMah = total),
                )
            }
        }
    }

    return PowerSnapshot(
        source = PowerSource.NONE,
        usageAccess = usageAccess,
        rows = emptyList(),
        totalMah = 0f,
        capacityMah = 0f,
        components = emptyList(),
        split = PowerSplit(),
    )
}

/** 整机四段拆分：把每个 uid 的 fg/bg/fgs/cached 汇总。 */
private fun PowerStatsSnapshot.split(): PowerSplit = PowerSplit(
    fgMah = entries.sumOf { it.fgMah.toDouble() }.toFloat(),
    fgsMah = entries.sumOf { it.fgsMah.toDouble() }.toFloat(),
    bgMah = entries.sumOf { it.bgMah.toDouble() }.toFloat(),
    cachedMah = entries.sumOf { it.cachedMah.toDouble() }.toFloat(),
)

/** uid 条目 → 带标签的行。查不到包名的 uid（isolated / 内核）由「系统与其它」行兜底。 */
private fun resolvePowerRows(
    entries: List<PowerUidEntry>,
    totalMah: Float,
    cache: PowerPackageCache,
): List<PowerRow> {
    val denominator = if (totalMah > 0f) totalMah else entries.sumOf { it.powerMah.toDouble() }.toFloat()
    return entries.mapNotNull { entry ->
        val pkg = cache.packageForUid(entry.uid) ?: return@mapNotNull null
        val meta = cache.meta(pkg) ?: return@mapNotNull null
        val isSystem = meta.isSystem || entry.uid < Process.FIRST_APPLICATION_UID
        PowerRow(
            uid = entry.uid,
            stableKey = "uid:${entry.uid}",
            userId = entry.uid / 100_000,
            label = meta.label,
            packageName = pkg,
            isSystem = isSystem,
            powerMah = entry.powerMah,
            sharePct = if (denominator > 0f) entry.powerMah / denominator * 100f else 0f,
            fgMah = entry.fgMah,
            bgMah = entry.bgMah,
            fgsMah = entry.fgsMah,
            cachedMah = entry.cachedMah,
            fgMs = entry.fgMs,
            fgsMs = entry.fgsMs,
            cachedMs = entry.cachedMs,
            componentsMah = entry.componentsMah,
        )
    }
}

/** 估算路径：包名 → 行。userId 固定 0；图标与「应用信息」都按真实用户 0 处理。 */
private fun resolveEstimatedRows(
    foreground: List<UsageForegroundEntry>,
    estimatedMah: List<Float>,
    totalMah: Float,
    cache: PowerPackageCache,
): List<PowerRow> = foreground.mapIndexedNotNull { index, entry ->
    val meta = cache.meta(entry.packageName) ?: return@mapIndexedNotNull null
    val mah = estimatedMah.getOrElse(index) { 0f }
    PowerRow(
        uid = 0,
        stableKey = "pkg:${entry.packageName}",
        userId = 0,
        label = meta.label,
        packageName = entry.packageName,
        isSystem = meta.isSystem,
        powerMah = mah,
        sharePct = if (totalMah > 0f) mah / totalMah * 100f else 0f,
        fgMah = mah,
        fgMs = entry.foregroundMs,
    )
}

/** 包名 / 标签 / 是否系统应用的进程级缓存：5 分钟刷新不再重复打几百次 PackageManager。 */
private data class AppMeta(val label: String, val isSystem: Boolean)

private class PowerPackageCache(context: Context) {

    private val pm = context.packageManager

    // 两个线程会同时碰它们：快照在 IO 线程里查（`loadPowerSnapshot`），安装广播在主线程
    // `clear()`。普通 `HashMap` 在这种并发下会读到半更新的桶链，轻则查不到、重则死循环。
    private val uidPackages = ConcurrentHashMap<Int, String>()
    private val packageMeta = ConcurrentHashMap<String, AppMeta>()

    /**
     * 只缓存命中项。安装竞态 / 冻结应用查不到时不能写负缓存，否则新装应用
     * 在进程重启前永远不会出现在排行里。
     */
    fun packageForUid(uid: Int): String? {
        uidPackages[uid]?.let { return it }
        val pkg = runCatching {
            pm.getPackagesForUid(uid)?.firstOrNull { it.isNotBlank() }
        }.getOrNull() ?: return null
        uidPackages[uid] = pkg
        return pkg
    }

    fun meta(packageName: String): AppMeta? {
        packageMeta[packageName]?.let { return it }
        val meta = runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            AppMeta(
                label = pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: packageName,
                isSystem = (
                    info.flags and (
                        ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
                        )
                    ) != 0,
            )
        }.getOrNull() ?: return null
        packageMeta[packageName] = meta
        return meta
    }

    /** 安装 / 卸载 / 更新后整体作废：比逐条对账简单，且最多多打几次 PackageManager。 */
    fun clear() {
        uidPackages.clear()
        packageMeta.clear()
    }
}

/**
 * 表头：口径文字 + 两个常驻图标开关（排序 / 含系统应用）。
 *
 * 顶栏不再有 `⋯` 菜单：排序与「含系统应用」常驻，和资源监控同一套；范围切换点左侧文字；
 * 手动刷新交给 5 分钟自动刷新 + 回前台。
 *
 * 排版只保证「不截断」：口径文字最多两行，预计 / 会话备注另起一行自动换行，两个按钮固定在右侧。
 */
@Composable
private fun PowerHeader(
    label: String,
    note: String?,
    estimateText: String?,
    rangeStateLabel: String,
    onCard: Color,
    accent: Color,
    enabled: Boolean,
    sort: PowerSort,
    includeSystem: Boolean,
    range: PowerRange,
    onSort: (PowerSort) -> Unit,
    onToggleSystem: () -> Unit,
    onRange: (PowerRange) -> Unit,
) {
    val rangeToggleDesc = stringResource(R.string.grid_panel_power_range_toggle)
    val sortDesc = stringResource(R.string.grid_panel_power_sort_name)
    val systemDesc = stringResource(R.string.grid_panel_power_show_system)
    val showSecondLine = note != null || estimateText != null

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = PowerHeaderHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = PowerHeaderHeight)
                    .clipToBounds()
                    .then(
                        if (enabled) {
                            Modifier.pressClickable {
                                onRange(
                                    if (range == PowerRange.H24) PowerRange.SESSION else PowerRange.H24,
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    // 只有一个动作名不够：TalkBack 停在上面也不知道「现在到底是哪个范围」。
                    .semantics {
                        contentDescription = rangeToggleDesc
                        stateDescription = rangeStateLabel
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (label.isNotEmpty()) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = onCard.copy(alpha = 0.8f),
                        // 最多两行：宁可长高，也不把「自上次充电」截成「自上次…」。
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PowerHeaderToggle(
                icon = LunoIcons.SortByAlpha,
                active = sort == PowerSort.NAME,
                description = sortDesc,
                onCard = onCard,
                accent = accent,
                enabled = enabled,
                onClick = {
                    onSort(if (sort == PowerSort.NAME) PowerSort.POWER else PowerSort.NAME)
                },
            )
            PowerHeaderToggle(
                icon = LunoIcons.Android,
                active = includeSystem,
                description = systemDesc,
                onCard = onCard,
                accent = accent,
                enabled = enabled,
                onClick = onToggleSystem,
            )
        }

        if (showSecondLine) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (note != null) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = onCard.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                }
                if (estimateText != null) {
                    Text(
                        text = estimateText,
                        style = MaterialTheme.typography.labelSmall,
                        color = onCard.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 顶栏图标开关：36dp 命中区，选中用主色，和资源监控的列表头同款。 */
@Composable
private fun PowerHeaderToggle(
    icon: LunoIcon,
    active: Boolean,
    description: String,
    onCard: Color,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(PowerHeaderHeight)
            .clip(CircleShape)
            .then(if (enabled) Modifier.pressClickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = null,
            tint = if (active) accent else onCard.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * 摘要：功耗 / 总计 / 容量 / 自上次充电 / 预计。
 *
 * 用 FlowRow 整体换行，不再按固定槽位分两行——宽度或字体一变大，旧写法会把后面的信息裁掉。
 * 每一项都是不可拆的整体，行数由空间决定，多出来的高度由滚动区吸收。
 */
@Composable
private fun PowerSummary(
    items: List<Pair<String, Float>>,
    onCard: Color,
) {
    if (items.isEmpty()) return
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEach { (text, alpha) ->
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = onCard.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 整页的「耗电构成」：默认收起，展开后显示组件条 + 前后台拆分。 */
@Composable
private fun PowerBreakdownSection(
    expanded: Boolean,
    onToggle: () -> Unit,
    componentBars: List<PowerComponentBar>,
    split: PowerSplit,
    colors: List<Color>,
    onCard: Color,
    enabled: Boolean,
) {
    val expandLabel = stringResource(R.string.grid_panel_power_expand)
    val collapseLabel = stringResource(R.string.grid_panel_power_collapse)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 32dp 低于 36dp 基线：整行可点、左右没有相邻命中区，且只是展开/收起的辅助入口。
                .heightIn(min = 32.dp)
                .then(if (enabled) Modifier.pressClickable(onClick = onToggle) else Modifier)
                .semantics {
                    contentDescription = if (expanded) {
                        collapseLabel
                    } else {
                        expandLabel
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded) LunoIcons.ExpandLess.vector else LunoIcons.ExpandMore.vector,
                contentDescription = null,
                tint = onCard.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.grid_panel_power_components),
                style = MaterialTheme.typography.labelSmall,
                color = onCard.copy(alpha = 0.6f),
                maxLines = 1,
            )
        }
        if (expanded) {
            if (componentBars.isNotEmpty()) {
                PowerComponentChart(
                    rows = componentBars,
                    onCard = onCard,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(5.dp))
            }
            if (!split.isEmpty) {
                PowerSplitBar(split = split, colors = colors, onCard = onCard)
                SplitLegend(
                    split = split,
                    colors = colors,
                    onCard = onCard,
                    measured = true,
                    modifier = Modifier.padding(top = 3.dp),
                )
                Spacer(Modifier.height(5.dp))
            }
        }
    }
}

/** 四段图例：前台 / 前台服务 / 后台 / 缓存。 */
@Composable
private fun SplitLegend(
    split: PowerSplit,
    colors: List<Color>,
    onCard: Color,
    measured: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!measured) return
    val labels = listOf(
        R.string.grid_panel_power_split_fg to split.fgMah,
        R.string.grid_panel_power_split_fgs to split.fgsMah,
        R.string.grid_panel_power_split_bg to split.bgMah,
        R.string.grid_panel_power_split_cached to split.cachedMah,
    )
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        labels.forEachIndexed { index, (labelRes, value) ->
            if (value > 0f) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.getOrElse(index) { onCard }),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "${stringResource(labelRes)} ${formatMah(value)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = onCard.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 授权提示：两条数据源各自可点，文案与实际动作一致。 */
@Composable
private fun GrantHint(
    enabled: Boolean,
    accent: Color,
    onCard: Color,
    onRequestShizuku: () -> Unit,
    onOpenUsageAccess: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = LunoIcons.BatteryChargingFull.vector,
                contentDescription = null,
                tint = accent.copy(alpha = 0.8f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.grid_panel_power_need_source),
                style = MaterialTheme.typography.labelSmall,
                color = onCard.copy(alpha = 0.7f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = stringResource(R.string.grid_panel_power_grant_shizuku),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            modifier = Modifier
                .padding(start = 22.dp)
                .then(if (enabled) Modifier.pressClickable(onClick = onRequestShizuku) else Modifier),
        )
        Text(
            text = stringResource(R.string.grid_panel_power_grant_usage),
            style = MaterialTheme.typography.labelSmall,
            color = accent.copy(alpha = 0.75f),
            maxLines = 1,
            modifier = Modifier
                .padding(start = 22.dp)
                .then(if (enabled) Modifier.pressClickable(onClick = onOpenUsageAccess) else Modifier),
        )
    }
}

/**
 * 已有系统统计、只缺「使用情况访问」：数字照常可看，缺的是曲线时段里的活跃应用图标。
 *
 * 这条不伪装成「完全不能用」——只说明缺哪一项并给「去开启」；整行可点，部件与整页面板共用。
 */
@Composable
private fun UsageGrantHint(
    enabled: Boolean,
    accent: Color,
    onCard: Color,
    onOpenUsageAccess: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PowerRowHeight)
            .then(if (enabled) Modifier.pressClickable(onClick = onOpenUsageAccess) else Modifier)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = LunoIcons.BatteryChargingFull.vector,
            contentDescription = null,
            tint = accent.copy(alpha = 0.8f),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.grid_panel_power_usage_missing),
            style = MaterialTheme.typography.labelSmall,
            color = onCard.copy(alpha = 0.7f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.grid_panel_power_usage_grant),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
        )
    }
}

/**
 * 打开系统「使用情况访问」页。部分 ROM 没有这个 action，逐级回退到应用详情 / 系统设置；
 * 全部失败必须给 toast——引导入口不能点了没反应。
 */
private fun openUsageAccessSettings(context: Context) {
    val appContext = context.applicationContext
    val intents = listOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${appContext.packageName}".toUri(),
        ),
        Intent(Settings.ACTION_SETTINGS),
    )
    intents.forEach { intent ->
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { appContext.startActivity(intent) }.isSuccess) return
    }
    showToastLong(R.string.grid_panel_power_usage_no_settings)
}

/** 一行应用：图标 + 名称 + 时长 + mAh + 占比；点按展开分项，展开区里可进系统应用详情。 */
@Composable
private fun PowerAppRow(
    row: PowerRow,
    measured: Boolean,
    showBar: Boolean,
    showTime: Boolean,
    showMah: Boolean,
    showPct: Boolean,
    accent: Color,
    onCard: Color,
    enabled: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenDetails: (() -> Unit)?,
) {
    val context = LocalContext.current
    val icon = if (row.packageName.isNotBlank()) {
        rememberAppDrawable("app/${row.userId}/${row.packageName}") {
            AppIcons.drawable(context, row.packageName, userId = row.userId)
        }
    } else {
        null
    }
    val mahText = if (measured) formatMah(row.powerMah) else null
    val pctText = formatSharePct(row.sharePct)
    val rowDesc = stringResource(
        R.string.grid_panel_power_row_desc,
        row.label,
        mahText ?: "—",
        pctText,
    )
    val expandable = row.packageName.isNotBlank()

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = PowerRowHeight)
                .then(if (enabled && expandable) Modifier.pressClickable(onClick = onToggle) else Modifier)
                .semantics { contentDescription = rowDesc }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                AsyncImage(
                    model = icon,
                    contentDescription = null,
                    modifier = Modifier.size(PowerIconSize),
                    imageLoader = context.imageLoader,
                )
            } else {
                Icon(
                    imageVector = LunoIcons.Android.vector,
                    contentDescription = null,
                    tint = onCard.copy(alpha = 0.6f),
                    modifier = Modifier.size(PowerIconSize),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = row.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = onCard,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showTime) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = formatDuration(row.fgMs),
                    modifier = Modifier.width(PowerTimeColW),
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard.copy(alpha = 0.45f),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            if (showMah && measured && mahText != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = mahText,
                    modifier = Modifier.width(PowerMahColW),
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard.copy(alpha = if (mahText == "—") 0.35f else 0.8f),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            if (showPct) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = pctText,
                    modifier = Modifier.width(PowerPctColW),
                    style = MaterialTheme.typography.labelSmall,
                    color = onCard,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        if (showBar) {
            PowerRowBar(
                fraction = row.sharePct / 100f,
                color = accent,
                modifier = Modifier.padding(start = 26.dp, end = 2.dp),
            )
        }
        if (expanded && expandable) {
            PowerAppDetail(
                row = row,
                measured = measured,
                accent = accent,
                onCard = onCard,
                onOpenDetails = onOpenDetails,
            )
        }
    }
}

/** 展开的分项：前后台 mAh + 时长 + 组件明细 + 应用信息入口。 */
@Composable
private fun PowerAppDetail(
    row: PowerRow,
    measured: Boolean,
    accent: Color,
    onCard: Color,
    onOpenDetails: (() -> Unit)?,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp, end = 2.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (measured) {
            if (row.fgMah > 0f || row.fgMs > 0L) {
                DetailLine(
                    R.string.grid_panel_power_detail_fg,
                    formatMah(row.fgMah).takeIf { row.fgMah > 0f },
                    formatDuration(row.fgMs).takeIf { row.fgMs > 0L },
                    onCard,
                )
            }
            if (row.fgsMah > 0f || row.fgsMs > 0L) {
                DetailLine(
                    R.string.grid_panel_power_detail_fgs,
                    formatMah(row.fgsMah).takeIf { row.fgsMah > 0f },
                    formatDuration(row.fgsMs).takeIf { row.fgsMs > 0L },
                    onCard,
                )
            }
            if (row.bgMah > 0f) {
                DetailLine(
                    R.string.grid_panel_power_detail_bg,
                    formatMah(row.bgMah),
                    null,
                    onCard,
                )
            }
            if (row.cachedMah > 0f || row.cachedMs > 0L) {
                DetailLine(
                    R.string.grid_panel_power_detail_cached,
                    formatMah(row.cachedMah).takeIf { row.cachedMah > 0f },
                    formatDuration(row.cachedMs).takeIf { row.cachedMs > 0L },
                    onCard,
                )
            }
            val comps = row.componentsMah.entries
                .filter { it.value > 0f }
                .sortedByDescending { it.value }
                .take(ComponentLimit)
            if (comps.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    comps.forEach { (name, mah) ->
                        Text(
                            text = "${componentLabel(context, name)} ${formatMah(mah)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = onCard.copy(alpha = 0.6f),
                            maxLines = 1,
                        )
                    }
                }
            }
        } else {
            DetailLine(
                R.string.grid_panel_power_detail_fg,
                null,
                formatDuration(row.fgMs).takeIf { row.fgMs > 0L },
                onCard,
            )
        }
        if (onOpenDetails != null && row.packageName.isNotBlank()) {
            Text(
                text = stringResource(R.string.grid_panel_power_app_info),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                modifier = Modifier.pressClickable(onClick = onOpenDetails),
            )
        }
    }
}

@Composable
private fun DetailLine(labelRes: Int, value: String?, time: String?, onCard: Color) {
    val parts = listOfNotNull(value, time)
    if (parts.isEmpty()) return
    Text(
        text = "${stringResource(labelRes)} ${parts.joinToString(" · ")}",
        style = MaterialTheme.typography.labelSmall,
        color = onCard.copy(alpha = 0.6f),
        maxLines = 1,
    )
}

/** 当前功率文案：充电 / 功耗 / 已充满 / —。 */
@Composable
private fun powerSummaryText(power: BatteryPower?): String {
    val label = when (power?.status) {
        BatteryPowerStatus.CHARGING -> stringResource(R.string.grid_panel_power_charging)
        BatteryPowerStatus.FULL -> stringResource(R.string.grid_panel_power_full)
        BatteryPowerStatus.DISCHARGING -> stringResource(R.string.grid_panel_power_discharging)
        else -> stringResource(R.string.grid_panel_power_unknown)
    }
    val value = if (power?.status == BatteryPowerStatus.FULL) null else power?.powerMw
    return if (value == null) label else "$label ${formatPowerMw(value)}"
}

/** 组件名 → 本地化标签；未知键回落原始英文。 */
private fun componentLabel(context: Context, name: String): String {
    val res = when (name) {
        "screen" -> R.string.grid_panel_power_comp_screen
        "cpu" -> R.string.grid_panel_power_comp_cpu
        "audio" -> R.string.grid_panel_power_comp_audio
        "video" -> R.string.grid_panel_power_comp_video
        "wifi" -> R.string.grid_panel_power_comp_wifi
        "mobile_radio", "radio", "phone" -> R.string.grid_panel_power_comp_mobile_radio
        "sensors" -> R.string.grid_panel_power_comp_sensors
        "wakelock" -> R.string.grid_panel_power_comp_wakelock
        "camera" -> R.string.grid_panel_power_comp_camera
        "gnss" -> R.string.grid_panel_power_comp_gnss
        else -> 0
    }
    return if (res != 0) context.getString(res) else name.replace('_', ' ')
}
