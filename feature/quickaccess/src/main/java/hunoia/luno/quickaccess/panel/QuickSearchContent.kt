package hunoia.luno.quickaccess.panel
import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.model.AppUsageStats
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.MIN_HISTORY_CHARS
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.SRC_CLIP
import hunoia.luno.config.model.SearchEngine
import hunoia.luno.config.model.allEngines
import hunoia.luno.config.model.searchPool
import hunoia.luno.config.model.withUniqueEngineTriggers
import hunoia.luno.core.domain.ActionLibrarySettings
import hunoia.luno.quickaccess.BuildConfig
import hunoia.luno.quickaccess.query.ClipPools
import hunoia.luno.quickaccess.query.QuickSearchIndex
import hunoia.luno.quickaccess.query.SearchAction
import hunoia.luno.quickaccess.query.SearchIcon
import hunoia.luno.quickaccess.query.SearchResult
import hunoia.luno.quickaccess.query.pinnedKeyList
import hunoia.luno.quickaccess.query.searchOutcome
import hunoia.luno.quickaccess.query.topUsed
import hunoia.luno.ui.component.panel.awaitPanelExitFrame
import hunoia.luno.ui.icon.SearchIconCache
import hunoia.luno.ui.permission.rememberPermissionState
import hunoia.luno.ui.theme.panelSpec
import hunoia.luno.ui.theme.tween
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import hunoia.luno.core.LunoLog as Log
/** 搜索输入快照：snapshotFlow 跟踪块内读到的 State，值变化即重搜。 */
/** 搜索流的原子包：结果 + 对应的 query + 是否命中标识指令。 */
private data class SearchPacket(
    val text: String,
    val results: List<SearchResult>,
    val directive: Boolean,
)

/** 被 ACTION_OUTSIDE 收起的菜单快照：用于吞掉同一次点击里锚点按钮随后触发的重开。 */
private data class DismissedMenu(val key: String, val at: Long)

/** 覆盖一次按压 down→up 的时长（含慢速点按），又不至于吞掉刻意的再次点击。 */
private const val MENU_REOPEN_SUPPRESS_MS = 400L

/** 首屏图标预热上限：只解码当前可能露出的前几行，长尾交给列表可见时 Coil 按需加载。 */
private const val ICON_PREWARM_LIMIT = 24

/**
 * 输入防抖：连续按键只让最后一次真正跑全源搜索。
 *
 * 一次搜索要扫应用/快捷方式/动作/联系人/媒体/文件/短信/通话等全部来源，实测单键
 * 约 110ms CPU；`mapLatest` 只取消上一轮，来不及取消的中间轮仍是白跑。40ms 对输入
 * 延迟几乎无感，快速连打时能把轮次压到 1/3 左右。
 */
private const val SEARCH_DEBOUNCE_MS = 40L

private data class SearchSnapshot(
    val text: String,
    val entries: List<hunoia.luno.core.domain.ActionLibraryEntry>,
    val usage: AppUsageStats,
    val search: QuickSearchSettings,
    val clips: ClipPools,
)

/** 影响搜索结果的设置子集（纯值投影）：直接拿 QuickSearchSettings 当依赖会让改外观/删历史都触发全量重搜；recentQueries 有意排除。 */
private data class SearchInputs(
    val customEngines: List<SearchEngine>,
    val sourceTriggers: Map<String, String>,
    val searchClipboard: Boolean,
    val searchContacts: Boolean,
    val searchMusic: Boolean,
    val searchFiles: Boolean,
    val searchCalendar: Boolean,
    val searchSms: Boolean,
    val searchCalls: Boolean,
    val searchApps: Boolean,
    val searchShortcuts: Boolean,
    val searchActions: Boolean,
    val engineOrder: List<String>,
    val pinnedResults: Map<String, List<String>>,
    val pinnedQueryOrder: List<String>,
) {
    /** 反向拼回引擎/匹配层认的完整设置；recentQueries 与 UI 无关字段留默认值。 */
    fun toSettings() = QuickSearchSettings(
        customEngines = customEngines,
        sourceTriggers = sourceTriggers,
        searchClipboard = searchClipboard,
        searchContacts = searchContacts,
        searchMusic = searchMusic,
        searchFiles = searchFiles,
        searchCalendar = searchCalendar,
        searchSms = searchSms,
        searchCalls = searchCalls,
        searchApps = searchApps,
        searchShortcuts = searchShortcuts,
        searchActions = searchActions,
        engineOrder = engineOrder,
        pinnedResults = pinnedResults,
        pinnedQueryOrder = pinnedQueryOrder,
    )

    companion object {
        fun of(s: QuickSearchSettings) = SearchInputs(
            customEngines = s.customEngines,
            sourceTriggers = s.sourceTriggers,
            searchClipboard = s.searchClipboard,
            searchContacts = s.searchContacts,
            searchMusic = s.searchMusic,
            searchFiles = s.searchFiles,
            searchCalendar = s.searchCalendar,
            searchSms = s.searchSms,
            searchCalls = s.searchCalls,
            searchApps = s.searchApps,
            searchShortcuts = s.searchShortcuts,
            searchActions = s.searchActions,
            engineOrder = s.engineOrder,
            pinnedResults = s.pinnedResults,
            pinnedQueryOrder = s.pinnedQueryOrder,
        )
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable
internal fun QuickSearchContent(
    index: QuickSearchIndex,
    clipboardText: String?,
    closing: Boolean,
    locked: Boolean,
    onClose: () -> Unit,
    onExitFinished: () -> Unit,
    onResult: (SearchResult, String) -> Unit,
    onAction: (SearchAction, String) -> Unit,
    onTogglePin: (String, String) -> Unit,
    onOpenAppSettings: () -> Unit,
    initialQuery: String = "",
) {
    val libraryFlow = remember { hunoia.luno.domain.search.SearchCenter.actionLibrary }
    val libraryState by libraryFlow.collectAsState(initial = ActionLibrarySettings())
    val entries = libraryState.entries
    val usageFlow = remember { hunoia.luno.domain.search.SearchCenter.appUsage }
    val usageStats by usageFlow.collectAsState(initial = AppUsageStats())
    val searchSettingsFlow = remember { hunoia.luno.domain.search.SearchCenter.search }
    // initial 必须是归一化后的：未归一化的 seed 引擎 id 全为空串，首帧那几帧里引擎条按 id 做
    // LazyRow 的 item key 会撞成三个 ""（Key "" was already used 直接崩面板）。
    val searchSettings by searchSettingsFlow.collectAsState(
        initial = QuickSearchSettings().withUniqueEngineTriggers(),
    )
    // 剪贴板池：唯一来源是 ClipboardCenter 历史流；搜索层只吃投影，不再自己存一份。
    val clipHistoryState by ClipboardCenter.history.collectAsState(initial = ClipboardHistory())
    val clips = remember(clipHistoryState) {
        val (pinned, history) = clipHistoryState.searchPool()
        ClipPools(pinned = pinned, history = history)
    }
    var query by remember { mutableStateOf(TextFieldValue("")) }
    // 带词打开（识屏幽灵卡「搜索」）：预填并触发一次搜索；面板复用时随新词更新。
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) query = TextFieldValue(initialQuery)
    }
    var menuResult by remember { mutableStateOf<SearchResult?>(null) }
    // 图文双模式「每次询问」的待选动作（引擎条点击时置位）。
    var pendingAsk by remember { mutableStateOf<Pair<SearchAction.AskContent, String>?>(null) }
    val scope = rememberCoroutineScope()
    // 权限状态 + 媒体授权申请：数据装载效果（QuickSearchDataEffects）与空态授权行共用。
    val permCtx = LocalContext.current
    val act = permCtx as? Activity
    val contactsPerm = rememberPermissionState(android.Manifest.permission.READ_CONTACTS)
    val calendarPerm = rememberPermissionState(android.Manifest.permission.READ_CALENDAR)
    val smsPerm = rememberPermissionState(android.Manifest.permission.READ_SMS)
    val callsPerm = rememberPermissionState(android.Manifest.permission.READ_CALL_LOG)
    val ticks = remember { QuickSearchDataTicks() }
    val mediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { ticks.permTick++ }
    val grants = rememberMediaGrants(permCtx, act, ticks.permTick)
    QuickSearchDataEffects(
        index = index,
        settings = searchSettings,
        ticks = ticks,
        grants = grants,
        contactsPerm = contactsPerm,
        calendarPerm = calendarPerm,
        smsPerm = smsPerm,
        callsPerm = callsPerm,
    )
    // 行图标边长（展示与 flow 预热同源）：flow 里 resolve 进同步缓存，
    // composition 只做同步读，首帧即有图。
    val iconPx = with(LocalDensity.current) { 24.dp.toPx().toInt() }
    val appCtx = permCtx.applicationContext
    // 搜索搬出主线程：query 即时更新，结果流式回来；mapLatest 取消过期搜索，空串短路。
    // 依赖只留不会每帧变的东西：query 不进 key（块内 snapshotFlow 读），设置走 SearchInputs，tick 合成 dataVersion。
    val searchInputs = remember(searchSettings) { SearchInputs.of(searchSettings) }
    // 引擎/开关匹配只吃这两个（SearchInputs 已含其余），拼回完整设置只为沿用旧签名。
    val effectiveSearchSettings = remember(searchInputs) { searchInputs.toSettings() }
    // 启动统计是搜索输入但不重建流：用 rememberUpdatedState 包一层，由块内 snapshotFlow
    // 读取，统计变了会自动重发一次快照，下一次搜索自然带上新分，不用重建整条管道。
    val usageState = rememberUpdatedState(usageStats)
    // 动作库条目是普通值（不是 State）：snapshotFlow 闭包若直接捕获 `entries`，
    // 增删改动作库后仍会拿启动那一份旧列表，只能等 dataVersion 变化才刷新。
    // 必须和 usage/clips 一样包一层，块内读当前列表。
    val entriesState = rememberUpdatedState(entries)
    // 剪贴板池同理：内容变了由 snapshotFlow 自动重发一次快照，不用重建整条搜索管道。
    val clipsState = rememberUpdatedState(clips)
    // 应用索引版本：普通 @Volatile 字段 Compose 看不见，必须经 StateFlow 收集。
    val indexVersion by index.indexVersion.collectAsState()
    // dataVersion：数据源 tick / 索引版本，任一变化就重建搜索流并重搜一次。
    // 值本身不进快照，否则同一变化会被算两次。
    val dataVersion = ticks.contactsTick + ticks.mediaTick + ticks.calendarTick +
        ticks.smsTick + ticks.callsTick + indexVersion + ticks.permCacheTick
    val searchFlow = remember(
        appCtx,
        iconPx,
        searchInputs,
        effectiveSearchSettings,
        dataVersion,
    ) {
        snapshotFlow {
            // 块内只读快照里没装但会影响结果的值：query（打字即时触发）、
            // entries（动作库条目参与匹配，普通值走 entriesState）、usage（启动统计影响使用分）；
            // tick 已由 remember 的 key 带进闭包。
            SearchSnapshot(
                query.text,
                entriesState.value,
                usageState.value,
                effectiveSearchSettings,
                clipsState.value,
            )
        }.mapLatest { s ->
            // 非空输入先让出一小段：新的按键会取消当前块（含这里的 delay），
            // 只有停手超过 40ms 的那次才真正执行全源搜索。
            if (s.text.isNotBlank()) delay(SEARCH_DEBOUNCE_MS)
            val text = s.text
            if (text.isBlank()) {
                SearchPacket(text, emptyList(), directive = false)
            } else {
                withContext(Dispatchers.Default) {
                    val job = currentCoroutineContext()[Job]
                    val outcome = index.searchOutcome(
                        text,
                        s.entries,
                        s.usage,
                        s.search,
                        s.clips,
                        isActive = { job?.isActive != false },
                    )
                    // 发射前把 App/快捷方式行的图标 resolve 进同步缓存：UI 线程读到即画，
                    // 结果原子到达。已缓存的零开销，只有新包才解码；只预热首屏上限，
                    // 避免单字母查询把几百个包的图标串行解码后才发射结果。
                    val icons = HashSet<SearchIconCache.Key>()
                    for (r in outcome.results.asSequence().take(ICON_PREWARM_LIMIT)) {
                        val icon = r.icon
                        if (icon is SearchIcon.AppIcon && icon.bitmap == null) {
                            icons.add(SearchIconCache.Key(icon.packageName, icon.userId))
                        }
                    }
                    SearchIconCache.ensureAll(appCtx, icons, iconPx)
                    SearchPacket(text, outcome.results, outcome.directive)
                }
            }
        }
    }
    // 原子包：结果永远带着它对应的 query。到达前 results 留旧值，
    // 首字无旧值则继续显示空态——搜索分支只挂完整数据，不挂半成品。
    val packet by searchFlow.collectAsState(initial = SearchPacket("", emptyList(), directive = false))
    val results = packet.results
    val settled = packet.text == query.text
    // 历史行共用：长按删单条（搜索态/空态同一语义）。
    val deleteHistory: (String) -> Unit = { h ->
        scope.launch {
            runCatching {
                hunoia.luno.domain.search.SearchCenter.updateSearch {
                    it.copy(recentQueries = it.recentQueries.filterNot { q -> q == h })
                }
            }
        }
    }
    // 固定切换：写回唯一一份剪贴板历史（固定项不占未固定名额，取消固定回普通历史）。
    val togglePin: (String) -> Unit = { clip ->
        scope.launch {
            val entry = clipHistoryState.entries.firstOrNull {
                it.kind == hunoia.luno.config.model.ClipKind.TEXT && it.text.trim() == clip.trim()
            } ?: return@launch
            runCatching { ClipboardCenter.setPinned(entry.id, !entry.pinned) }
        }
    }
    val pinnedSet = remember(clips.pinned) { clips.pinned.toSet() }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(closing) {
        if (closing) {
            menuResult = null
        }
    }
    // 菜单 popup 非 focusable（见 ResultActionMenu）：收不到 back、也不随键盘联动，这两处收口。
    // 键盘 inset 一开始收缩就先收菜单：键盘收起（返回键/下滑收键盘）会让 imePadding 塌缩、
    // 锚点下移，菜单必须赶在布局移动前消失，否则又是跳动。previousIme 挡掉开场键盘还没弹出
    // （inset 恒 0）时对刚打开菜单的误清。
    val imeInsets = WindowInsets.ime
    val imeDensity = LocalDensity.current
    LaunchedEffect(imeInsets, imeDensity) {
        var previousIme = 0
        snapshotFlow { imeInsets.getBottom(imeDensity) }.collect { ime ->
            if (menuResult != null && ime < previousIme) menuResult = null
            previousIme = ime
        }
    }
    BackHandler(enabled = menuResult != null && !closing) { menuResult = null }
    BackHandler(enabled = pendingAsk != null && !closing) { pendingAsk = null }
    // 空态常用应用：放在条件分支外，面板生命周期内只跑一次 —— 写进分支里的话分支一退出
    // 就取消，来回切 query 会反复重启 IO。
    var topUsedApps by remember { mutableStateOf(emptyList<SearchResult>()) }
    LaunchedEffect(usageStats, indexVersion) {
        topUsedApps = withContext(Dispatchers.IO) {
            index.topUsed(usageStats)
        }
    }
    // 进出场动画状态：进场从 0.92/0 起播到 1，closing 置位后播到 0.95/0。
    val panelScale = remember { Animatable(0.92f) }
    val panelAlpha = remember { Animatable(0f) }
    val panelMotion = panelSpec(fullScreen = true)
    LaunchedEffect(Unit) {
        launch { panelScale.animateTo(1f, panelMotion.tween()) }
        launch { panelAlpha.animateTo(1f, panelMotion.tween()) }
    }
    LaunchedEffect(closing) {
        // 退场纯 alpha：全屏面板缩放重采样尾段发糊，是面板族里唯一的几何不对称例外
        // （ui-guidelines §5.1）；时长 / 曲线仍是同一个 panelSpec。播完才调 onExitFinished 拆窗：
        // 提前拆会掐断结尾。
        if (closing) {
            keyboard?.hide()
            panelAlpha.animateTo(0f, panelMotion.tween())
            if (BuildConfig.DEBUG) Log.i("LunoQuickSearch", "fadeDone=${System.currentTimeMillis()}")
            // 末帧先画出来再拆窗（ui-guidelines §5.1）：动画续体先于帧提交恢复。
            awaitPanelExitFrame()
            onExitFinished()
        }
    }
    // 退场中吞掉行点击：requestClose 幂等但 dispatch 不是，守一层。
    val safeResult: (SearchResult, String) -> Unit = { r, q -> if (!closing) onResult(r, q) }
    // 菜单 popup 非 focusable 后，锚点按钮上的一次点击 = down 时 ACTION_OUTSIDE 先收菜单、
    // up 时按钮 onClick 再开菜单，表现为"点三点永远重新打开而不是关闭"。记录刚被外部
    // 点击收起的 key + 时间戳，窗口期内同 key 的打开请求吞掉（三点即成开关）；换行/长按
    // 打开不受影响。一次性：任何打开尝试都会消费掉这条记录。
    var menuDismissal by remember { mutableStateOf<DismissedMenu?>(null) }
    val safeMenuOpen: (SearchResult) -> Unit = { result ->
        if (!closing) {
            val dismissal = menuDismissal
            val suppress = dismissal != null &&
                dismissal.key == result.key &&
                SystemClock.uptimeMillis() - dismissal.at < MENU_REOPEN_SUPPRESS_MS
            menuDismissal = null
            if (!suppress) menuResult = result
        }
    }
    // 结果菜单动作收口：先收菜单再上抛。
    val handleResultAction: (SearchAction, String) -> Unit = { action, q ->
        menuResult = null
        onAction(action, q)
    }
    val onMenuDismiss: () -> Unit = {
        menuResult?.let { menuDismissal = DismissedMenu(it.key, SystemClock.uptimeMillis()) }
        menuResult = null
    }
    // 当前 query 的结果级 Pin key 集：与索引层裁剪同一份口径（pinnedKeyList，含 MAX 截断）。
    val resultPinnedKeys = remember(searchSettings.pinnedResults, query.text) {
        searchSettings.pinnedKeyList(query.text).toSet()
    }
    val safeAction: (SearchAction, String) -> Unit = { a, q ->
        if (!closing) {
            // 「每次询问」：先弹选择器，选完再走 onAction 执行真正的打开动作。
            if (a is SearchAction.AskContent) pendingAsk = a to q else onAction(a, q)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 澎湃风进出场：底部轴心缩放 + 淡入淡出。进场 0.92→1/300ms 减速，
            // 退场 1→0.95/200ms 加速；退场中点击全部吞掉（closing 门控）。
            .graphicsLayer {
                scaleX = panelScale.value
                scaleY = panelScale.value
                alpha = panelAlpha.value
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !closing,
                onClick = onClose,
            ),
    ) {
        // statusBarsPadding：内容从状态栏下方开始，白卡压白图标会看不清，必须避让。
        // imePadding 放整列而不是输入框：键盘弹起时列表跟着收缩，否则底部行被键盘盖住。
        // Activity 已 enableEdgeToEdge，键盘跟随固定走 Compose 标准 imePadding。
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
        ) {
            // 分支按「数据完整」进：flow 发射 (queryText, results) 原子包，在途时不挂半成品 ——
            // 首字无旧数据继续显示空态，有旧数据先显示旧列表，到达后整批换。
            // 锁屏时结果里的剪贴行全部滤掉（展示隐藏，引擎侧不动）。
            val displayResults = remember(results, locked) {
                results.filterNot { locked && it.source == SRC_CLIP }
            }
            if (query.text.isNotBlank() && displayResults.isNotEmpty()) {
                // 搜索态：匹配的历史全部参展（点即回填，贴胶囊），结果排其上。
                // 标识指令（bb 新闻 / sms 138）下历史不参展：纯目标结果。
                val q = query.text.trim()
                // 指令态（bb 新闻 / sms 138）只回目标结果，历史行不参展：
                // 标志由搜索流回报，面板不再单独判一次（判一次要摸裸标识列表，可能触发全量查包）。
                val matches = if (packet.directive) {
                    emptyList()
                } else {
                    searchSettings.recentQueries.filter {
                        it.isNotBlank() && it.trim().length >= MIN_HISTORY_CHARS &&
                            !it.equals(q, ignoreCase = true) && it.contains(q, ignoreCase = true)
                    }
                }
                QuickSearchSearchList(
                    results = displayResults,
                    matches = matches,
                    pinnedSet = pinnedSet,
                    queryText = query.text,
                    menuResult = menuResult,
                    resultPinnedKeys = resultPinnedKeys,
                    listStyle = searchSettings.listStyle,
                    onQueryChange = { query = it },
                    onResultClick = safeResult,
                    onMenuOpen = safeMenuOpen,
                    onMenuDismiss = onMenuDismiss,
                    onResultAction = handleResultAction,
                    onToggleResultPin = onTogglePin,
                    onTogglePin = togglePin,
                    onDeleteHistory = deleteHistory,
                    modifier = Modifier.weight(1f),
                )
            } else if (query.text.isEmpty() || (!settled && query.text.isNotBlank())) {
                // 空串，或首字在途（有字、无旧数据、结果没到）：继续显示空态。
                // 剪贴板由 Activity.onWindowFocusChanged 喂进来（首开 composition 早于焦点）。
                QuickSearchEmptyList(
                    settings = searchSettings,
                    clipboardText = clipboardText,
                    clips = clips,
                    locked = locked,
                    used = topUsedApps,
                    queryText = query.text,
                    menuResult = menuResult,
                    resultPinnedKeys = resultPinnedKeys,
                    grants = grants,
                    contactsPerm = contactsPerm,
                    calendarPerm = calendarPerm,
                    smsPerm = smsPerm,
                    callsPerm = callsPerm,
                    mediaLauncher = mediaLauncher,
                    permCtx = permCtx,
                    pinnedSet = pinnedSet,
                    onQueryChange = { query = it },
                    onResultClick = safeResult,
                    onMenuOpen = safeMenuOpen,
                    onMenuDismiss = onMenuDismiss,
                    onResultAction = handleResultAction,
                    onToggleResultPin = onTogglePin,
                    onTogglePin = togglePin,
                    onDeleteHistory = deleteHistory,
                    onOpenAppSettings = onOpenAppSettings,
                    modifier = Modifier.weight(1f),
                )
            } else if (query.text.isBlank()) {
                // 全空格输入：标识提示（图标 来源名：标识），点即填入标识。
                QuickSearchTriggerHints(
                    settings = searchSettings,
                    onQueryChange = { query = it },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            QuickSearchEngineBar(
                engines = searchSettings.allEngines(),
                queryText = query.text,
                onEngineAction = safeAction,
            )
            // 回车确认 = 右侧 Check：打列表首位。引擎兜底 tier -1 垫底，计算器排表头，
            // 所以直接取 firstOrNull 即为确认目标，无需跳过特例。
            val confirmFirst: () -> Unit = {
                results.firstOrNull()?.let { safeResult(it, query.text.trim()) }
            }
            // 键盘动作对象 remember 住：每次重组新建 lambda 会让 OutlinedTextField 的
            // keyboardActions 参数恒变，破坏它的跳过。
            val keyboardActions = remember(results) {
                KeyboardActions(onSearch = { confirmFirst() })
            }
            QuickSearchField(
                value = query,
                onValueChange = { query = it },
                onConfirm = confirmFirst,
                keyboardActions = keyboardActions,
                focusRequester = focusRequester,
                asciiEnter = searchSettings.asciiEnterSearch,
            )
        }
        // 图文双模式「每次询问」：选文字搜索还是分享图片。
        pendingAsk?.let { (ask, q) ->
            ContentModeDialog(
                onDismiss = { pendingAsk = null },
                onTextSearch = {
                    pendingAsk = null
                    onAction(ask.textAction, q)
                },
                onShareImage = {
                    pendingAsk = null
                    onAction(SearchAction.PickImage(ask.imagePackageName), q)
                },
            )
        }
    }
}
