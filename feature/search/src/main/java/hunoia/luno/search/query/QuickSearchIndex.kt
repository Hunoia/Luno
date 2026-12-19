package hunoia.luno.search.query

import android.content.Context
import android.os.SystemClock
import hunoia.luno.bridge.launcher.LauncherInfo
import hunoia.luno.core.domain.ActionSearchEntry
import hunoia.luno.core.domain.AppInfo
import hunoia.luno.quickaccess.query.catalog.AppSearch
import hunoia.luno.quickaccess.query.catalog.DisabledAppQuery
import hunoia.luno.search.QuickLaunchFacade
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import hunoia.luno.core.LunoLog as Log

/**
 * 应用/快捷方式索引快照：一次 refresh 内三个关联字段同时发布，
 * search 侧不会看到「新 apps + 旧 shortcuts/disabledPkgs」的跨代组合。
 */
data class AppIndexData(
    val apps: List<AppInfo> = emptyList(),
    val disabledPkgs: Set<String> = emptySet(),
    val shortcuts: List<LauncherInfo.ShortcutInfo> = emptyList(),
)

/**
 * 快速搜索索引：懒加载各数据源，按 query 的单字 token 做拼音/首字母/原文 tier 匹配。
 * 加载分两层：[ensureLoaded] 只做无 IO 的定义表；[refreshApps] 查包（含禁用应用）必须在后台线程调，
 * 由 overlay 的 show() 触发，[search] 内保留兜底。
 */
class QuickSearchIndex(internal val context: Context) {

    internal var actions: List<ActionSearchEntry> = emptyList()

    /** 应用/快捷方式/禁用包同代发布，避免读者拼出跨代数据。 */
    @Volatile internal var appData = AppIndexData()

    /** 联系人缓存：面板打开后在 IO 线程一次性加载，打字时只查内存。 */
    internal var contacts: List<ContactRow> = emptyList()

    /** 笔记快照：主进程经 NotesReadPort 提供；面板打开后在 IO 线程拉一次，打字只查内存。 */
    internal var notes: List<hunoia.luno.config.model.records.NoteSearchHit> = emptyList()

    @Volatile internal var defsLoaded = false

    @Volatile internal var appsLoaded = false

    @Volatile internal var contactsLoaded = false

    @Volatile internal var notesTried = false

    // ---- P3 媒体/文件：与联系人同一策略（面板打开 IO 一次加载，打字只查内存） ----

    internal var tracks: List<AudioTrackRow> = emptyList()
    internal var mediaFiles: List<MediaFileRow> = emptyList()
    internal var docs: List<DocFileRow> = emptyList()

    // 分源 loaded：后授权回来要补装，没试过的源才试，已试过的不重复查库。
    @Volatile internal var audioTried = false

    @Volatile internal var galleryTried = false

    @Volatile internal var docsTried = false

    // ---- 日历/短信/通话：与联系人同一策略（IO 一次加载，打字只查内存） ----

    internal var events: List<CalendarRow> = emptyList()
    internal var smsList: List<SmsRow> = emptyList()
    internal var callList: List<CallRow> = emptyList()

    @Volatile internal var calendarTried = false

    @Volatile internal var smsTried = false

    @Volatile internal var callsTried = false

    /** 会话数据最近一次打开面板的时间（elapsedRealtime）；0 = 没有可复用数据。 */
    @Volatile private var sessionTouchedAtMs = 0L

    /** 加载互斥：各源"查一次就够"的闸门靠它保证只跑一遍。 */
    private val loadLock = Any()

    @Volatile private var refreshingApps = false

    @Volatile private var invalidateRequested = false

    /**
     * 索引版本：ensureLoaded / refreshApps 发布新数据后自增。
     * Compose 侧不能直接观察 @Volatile 字段，用 StateFlow 把「数据变了」带进重组。
     */
    private val _indexVersion = MutableStateFlow(0)
    val indexVersion: StateFlow<Int> = _indexVersion.asStateFlow()

    /**
     * 面板打开时调：会话数据按 [SESSION_TTL_MS] 保留，只有真的过期才释放。
     *
     * 旧实现每次关面板都清空（见 [trimSessionSources]），下次打开必须把联系人 / 媒体 /
     * 文件 / 日历 / 短信 / 通话全部重扫一遍并重建拼音索引；大图库上单次打开 0.5s CPU 量级。
     */
    fun beginSession(nowMs: Long = SystemClock.elapsedRealtime()) {
        val last = sessionTouchedAtMs
        if (last != 0L && nowMs - last >= SESSION_TTL_MS) {
            trimSessionSources()
        }
        sessionTouchedAtMs = nowMs
    }

    /** 关闭面板等时机调用：仍在 TTL 内就保留，下次打开直接复用。 */
    fun trimSessionSourcesIfExpired(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val last = sessionTouchedAtMs
        if (last == 0L || nowMs - last < SESSION_TTL_MS) return false
        trimSessionSources()
        return true
    }

    /**
     * 释放体积大、且下次可重新扫描的会话数据（联系人/媒体/文件/日历/短信/通话）。
     * 应用与快捷方式索引保留，避免再次全量查 PackageManager。
     */
    fun trimSessionSources() {
        contacts = emptyList()
        contactsLoaded = false
        notes = emptyList()
        notesTried = false
        tracks = emptyList()
        mediaFiles = emptyList()
        docs = emptyList()
        audioTried = false
        galleryTried = false
        docsTried = false
        events = emptyList()
        smsList = emptyList()
        callList = emptyList()
        calendarTried = false
        smsTried = false
        callsTried = false
        // 拼音索引是这轮会话的内存/CPU 大头；列表都丢了就没必要继续占着 48k 条。
        // 仍保留应用/快捷方式索引（下次打开不重扫 PackageManager），它们按需重建。
        AppSearch.trimPinyinCache()
        sessionTouchedAtMs = 0L
    }

    fun ensureLoaded() {
        if (defsLoaded) return
        // 先在局部变量里建好，再一次性发布：并发下不能出现「已加载但 actions 还是空」，
        // 否则搜应用名直接整表丢失。
        // 动作条目来自契约端口（architecture §9.4）：搜索不认识 ActionDefinitions。
        val builtActions = hunoia.luno.search.SearchCapabilities.actionSearch.index()
        synchronized(loadLock) {
            if (defsLoaded) return
            actions = builtActions
            defsLoaded = true
            _indexVersion.value++
        }
    }

    suspend fun refreshApps() {
        // 已加载就跳过：每次调用都全量查包 + 查快捷方式（PackageManager 几百毫秒），
        // 面板重开一次就白跑一次。需要重刷（装卸应用）由调用方先失效后调。
        if (appsLoaded) return
        synchronized(loadLock) {
            if (appsLoaded || refreshingApps) return
            refreshingApps = true
        }
        try {
            val combined = DisabledAppQuery.queryQuickAppLauncherApps(context, hunoia.luno.search.SearchCenter.latestShowSystemApps())
            // 静态 XML + 已导入的动态快捷方式：动态入口不在 shortcuts.xml 里，
            // 只查静态定义会让它们搜不到。
            val builtShortcuts = QuickLaunchFacade.queryShortcutsIncludingImported(context)
                .flatMap { it.shortcuts }
            AppSearch.warmIndexes(combined.apps)
            AppSearch.warmShortcutIndexes(builtShortcuts)
            // 图标不在这里预热：flow 在发射结果前按需 resolve（SearchIconCache），
            // 只解码露出的行；全量 enqueue 又慢又跟首搜 race。
            synchronized(loadLock) {
                appData = AppIndexData(
                    apps = combined.apps,
                    disabledPkgs = combined.disabledPkgs,
                    shortcuts = builtShortcuts,
                )
                appsLoaded = true
                _indexVersion.value++
            }
        } catch (e: Exception) {
            // PackageManager/快捷方式查询在个别 ROM 上会抛；保留旧数据并留待下次重试，
            // 不让异常冒泡杀掉 Activity 或 Compose 协程。
            Log.e("LunoSearch", "refreshApps failed", e)
        } finally {
            val rerun = synchronized(loadLock) {
                refreshingApps = false
                val rerun = invalidateRequested
                invalidateRequested = false
                if (rerun) appsLoaded = false
                rerun
            }
            // 扫描期间又收到装卸应用：本轮数据已过期，立即重扫一次。
            if (rerun) refreshApps()
        }
    }

    /** 强制重刷应用索引（装卸应用后）：清闸门再走 [refreshApps]。 */
    suspend fun invalidateApps() {
        val duringRefresh = synchronized(loadLock) {
            appsLoaded = false
            if (refreshingApps) {
                invalidateRequested = true
                true
            } else {
                false
            }
        }
        if (!duringRefresh) refreshApps()
    }

    /**
     * 只标记应用索引过期，不立刻重扫。用于进程级缓存的后台包广播：面板没开时装卸应用
     * 不应触发 PackageManager 全量扫描（耗电），等下次 [refreshApps] 再补。
     */
    fun markAppsStale() {
        synchronized(loadLock) {
            appsLoaded = false
            if (refreshingApps) invalidateRequested = true
        }
    }

    private companion object {
        /**
         * 会话数据 TTL：与 [QuickSearchIndexProvider] 的索引 TTL 对齐。
         * 期间多次开关搜索只查内存；过期后的第一次打开再全量装载。
         */
        const val SESSION_TTL_MS = 10 * 60 * 1000L
    }
}
