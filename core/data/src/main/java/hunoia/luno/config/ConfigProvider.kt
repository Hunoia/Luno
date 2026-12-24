package hunoia.luno.config

import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.QuickAppSnapshot
import hunoia.luno.config.model.QuickLauncherGeometry
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.data.AnnotateSettings
import hunoia.luno.config.model.data.AppControlSettings
import hunoia.luno.config.model.data.AutoBackupSettings
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GlobalGestureSettings
import hunoia.luno.config.model.data.SubGestureSettings
import hunoia.luno.config.model.data.withResolvedName
import hunoia.luno.config.model.record
import hunoia.luno.config.model.records.CalendarConflictPolicy
import hunoia.luno.config.model.records.CalendarReminderMode
import hunoia.luno.config.model.records.TodoConfig
import hunoia.luno.config.model.records.TodoGroupRemoval
import hunoia.luno.config.model.records.TodoGroupTemplate
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.system.AppUsageStats
import hunoia.luno.config.model.system.BatteryHistory
import hunoia.luno.config.model.system.BatterySample
import hunoia.luno.config.model.system.appended
import hunoia.luno.config.model.withUniqueEngineTriggers
import hunoia.luno.config.model.withValidHomeNavigation
import hunoia.luno.config.repository.AppUsageRepository
import hunoia.luno.config.repository.QuickLauncherRepository
import hunoia.luno.config.store.SettingsFlowCache
import hunoia.luno.config.store.SettingsStoreRegistry
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.ActionLibrarySettings
import hunoia.luno.core.domain.DynamicShortcutRefs
import hunoia.luno.core.domain.HomeSwitchSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

object ConfigProvider {
    private val stores by lazy { SettingsStoreRegistry.instance }
    private val quickLauncherRepository by lazy { QuickLauncherRepository(stores) }
    private val appUsageRepository by lazy { AppUsageRepository(stores) }

    // settings 页的同步兜底源：兜底值必须是**真实值**，不能用空默认（见 SettingsFlowCache 注释）。
    private val initialCache = SettingsFlowCache { InitialSettings() }
    private val advancedCache = SettingsFlowCache { AdvancedSettings() }
    private val gestureCache = SettingsFlowCache { GestureSettings() }
    private val actionCache = SettingsFlowCache { ActionSettings() }
    private val buttonCache = SettingsFlowCache { emptyList<GestureButton>() }
    private val subGestureCache = SettingsFlowCache { SubGestureSettings() }
    private val actionLibraryCache = SettingsFlowCache { ActionLibrarySettings() }
    private val quickSearchCache = SettingsFlowCache { QuickSearchSettings() }
    private val quickAppLauncherCache = SettingsFlowCache { QuickAppLauncherSettings() }
    private val globalGestureCache = SettingsFlowCache { GlobalGestureSettings() }
    private val todoCache = SettingsFlowCache { TodoConfig() }
    private val autoBackupCache = SettingsFlowCache { AutoBackupSettings() }

    fun latestInitialSettings(): InitialSettings = initialCache.latest()

    fun latestAdvancedSettings(): AdvancedSettings = advancedCache.latest()

    fun latestGestureSettings(): GestureSettings = gestureCache.latest()

    fun latestActionSettings(): ActionSettings = actionCache.latest()

    fun latestGestureButtons(): List<GestureButton> = buttonCache.latest()

    fun latestSubGestureSettings(): SubGestureSettings = subGestureCache.latest()

    fun latestActionLibrarySettings(): ActionLibrarySettings = actionLibraryCache.latest()

    fun latestQuickSearchSettings(): QuickSearchSettings = quickSearchCache.latest()

    fun latestQuickAppLauncherSettings(): QuickAppLauncherSettings = quickAppLauncherCache.latest()

    fun latestGlobalGestureSettings(): GlobalGestureSettings = globalGestureCache.latest()

    fun latestTodoConfig(): TodoConfig = todoCache.latest()

    fun latestAutoBackupSettings(): AutoBackupSettings = autoBackupCache.latest()

    val initialSettings: Flow<InitialSettings> = initialCache.observe(stores.initialSettings)
    val advancedSettings: Flow<AdvancedSettings> = advancedCache.observe(stores.advancedSettings.map { it.withValidHomeNavigation() })
    val gestureSettings: Flow<GestureSettings> = gestureCache.observe(stores.gestureSettings)
    val actionSettings: Flow<ActionSettings> = actionCache.observe(stores.actionSettings)
    val gestureButtons: Flow<List<GestureButton>> =
        buttonCache.observe(stores.gestureButtons.map { buttons -> buttons.map { it.withResolvedName() } })

    /** 识别区（全屏手势）：总开关 + 区列表。 */
    val globalGesture: Flow<GlobalGestureSettings> =
        globalGestureCache.observe(stores.globalGesture)
    val quickAppLauncherSettings: Flow<QuickAppLauncherSettings> = quickAppLauncherCache.observe(stores.quickAppLauncherSettings)
    val appUsageStats: Flow<AppUsageStats> = stores.appUsageStats

    /** 电量 / 功率历史：7 天瞬态曲线数据，不进备份。 */
    val batteryHistory: Flow<BatteryHistory> = stores.batteryHistory
    val subGestureSettings: Flow<SubGestureSettings> = subGestureCache.observe(stores.subGestureSettings)
    val actionLibrarySettings: Flow<ActionLibrarySettings> =
        actionLibraryCache.observe(stores.actionLibrarySettings)
    val quickSearchSettings: Flow<QuickSearchSettings> =
        quickSearchCache.observe(stores.quickSearchSettings)

    /** 标注偏好（每工具风格 + 工具条位置）：两宿主共用，笔迹不落盘。 */
    val annotateSettings: Flow<AnnotateSettings> = stores.annotateSettings

    /** 剪贴板历史：设备本地派生数据；固定项随备份导出，普通历史不导出。 */
    val clipboardHistory: Flow<ClipboardHistory> = stores.clipboardHistory
    val clipboardSettings: Flow<ClipboardSettings> = stores.clipboardSettings

    /** 定时自动备份状态：设备本地派生数据，不进备份、不被 resetAll 清掉。 */
    val autoBackup: Flow<AutoBackupSettings> = autoBackupCache.observe(stores.autoBackup)

    /** 应用冻结：一键名单（不含系统禁用状态）。 */
    val appControlSettings: Flow<AppControlSettings> = stores.appControlSettings

    /** 动态快捷方式导入记录：设备本地系统授权引用，不进备份。 */
    val dynamicShortcutRefs: Flow<DynamicShortcutRefs> = stores.dynamicShortcutRefs

    /** 习惯配置：习惯定义 + 打卡记录。部件与管理页都订阅它。 */

    /** 代办配置：代办列表（一次性任务）。部件与管理页都订阅它。 */
    val todoConfig: Flow<TodoConfig> = todoCache.observe(stores.todoConfig)

    /** 趋势配置：指标定义 + 按指标分组的数值记录。部件与管理页都订阅它。 */

    suspend fun getInitialSettings(): InitialSettings = stores._initialSettings.data.first()

    suspend fun getAdvancedSettings(): AdvancedSettings = stores._advancedSettings.data.first()

    suspend fun getGestureSettings(): GestureSettings = stores._gestureSettings.data.first()

    suspend fun getActionSettings(): ActionSettings = stores._actionSettings.data.first()

    suspend fun getGestureButtons(): List<GestureButton> = stores._gestureButtons.data
        .first()
        .map { it.withResolvedName() }

    suspend fun getGlobalGesture(): GlobalGestureSettings = stores._globalGesture.data.first()

    suspend fun getSubGestureSettings(): SubGestureSettings = stores._subGestureSettings.data.first()

    suspend fun getActionLibrarySettings(): ActionLibrarySettings = stores._actionLibrarySettings.data.first()

    suspend fun getAnnotateSettings(): AnnotateSettings = stores._annotateSettings.data.first()

    suspend fun getAppControlSettings(): AppControlSettings = stores._appControlSettings.data.first()

    suspend fun getClipboardSettings(): ClipboardSettings = stores._clipboardSettings.data
        .first()
        .coerced()

    suspend fun getAutoBackup(): AutoBackupSettings = stores._autoBackup.data.first().coerced().also(autoBackupCache::publish)

    suspend fun getDynamicShortcutRefs(): DynamicShortcutRefs = stores._dynamicShortcutRefs.data.first()

    suspend fun updateDynamicShortcutRefs(
        transform: suspend (DynamicShortcutRefs) -> DynamicShortcutRefs,
    ) {
        stores._dynamicShortcutRefs.updateData(transform)
    }

    suspend fun getHomeSwitchSnapshot(): HomeSwitchSnapshot = stores._homeSwitchSnapshot.data.first()

    suspend fun updateHomeSwitchSnapshot(
        transform: suspend (HomeSwitchSnapshot) -> HomeSwitchSnapshot,
    ) {
        stores._homeSwitchSnapshot.updateData(transform)
    }

    /** 写回后返回收敛过的新值：执行时刻 / 保留份数越界不会落盘。 */
    suspend fun updateAutoBackup(transform: suspend (AutoBackupSettings) -> AutoBackupSettings): AutoBackupSettings = stores._autoBackup.updateData { transform(it).coerced() }.also(autoBackupCache::publish)

    suspend fun updateInitialSettings(transform: suspend (InitialSettings) -> InitialSettings) {
        stores._initialSettings.updateData(transform)
    }

    suspend fun updateAdvancedSettings(transform: suspend (AdvancedSettings) -> AdvancedSettings) {
        stores._advancedSettings.updateData { transform(it.withValidHomeNavigation()) }
    }

    suspend fun updateActionSettings(transform: suspend (ActionSettings) -> ActionSettings) {
        stores._actionSettings.updateData(transform)
    }

    /**
     * 写盘后把「真实值兜底」缓存对齐到 DataStore 当前值：`updateData` 返回时内存已是新值，
     * 但流回推是异步的——写完立刻导航走的页面（调色板选择 / 新建、黑名单保存）会在
     * resume 那一帧读到旧缓存，表现为「选了没生效 / 返回后又变回去」。
     */
    suspend fun syncLatestActionSettings() {
        actionCache.publish(stores._actionSettings.data.first())
    }

    suspend fun updateGestureSettings(transform: suspend (GestureSettings) -> GestureSettings) {
        stores._gestureSettings.updateData(transform)
    }

    suspend fun updateGestureButtons(transform: suspend (List<GestureButton>) -> List<GestureButton>) {
        stores._gestureButtons.updateData(transform)
    }

    suspend fun updateGlobalGesture(transform: suspend (GlobalGestureSettings) -> GlobalGestureSettings) {
        stores._globalGesture.updateData(transform)
    }

    suspend fun updateQuickAppLauncherSettings(transform: suspend (QuickAppLauncherSettings) -> QuickAppLauncherSettings) {
        stores._quickAppLauncherSettings.updateData(transform)
    }

    suspend fun updateSubGestureSettings(transform: suspend (SubGestureSettings) -> SubGestureSettings) {
        stores._subGestureSettings.updateData(transform)
    }

    suspend fun updateActionLibrarySettings(transform: suspend (ActionLibrarySettings) -> ActionLibrarySettings) {
        stores._actionLibrarySettings.updateData(transform)
    }

    suspend fun updateQuickSearchSettings(transform: suspend (QuickSearchSettings) -> QuickSearchSettings) {
        stores._quickSearchSettings.updateData { current ->
            // 先归一化再交给 transform：transform 常按引擎 id 匹配/改写，
            // 拿到的必须是界面看到的那份（空 id 在归一化里补齐），否则改不动。
            transform(current.withUniqueEngineTriggers()).withUniqueEngineTriggers()
        }
    }

    suspend fun updateAnnotateSettings(transform: suspend (AnnotateSettings) -> AnnotateSettings) {
        stores._annotateSettings.updateData(transform)
    }

    suspend fun updateAppControlSettings(transform: suspend (AppControlSettings) -> AppControlSettings) {
        stores._appControlSettings.updateData(transform)
    }

    suspend fun updateQuickAppLauncherLayout(
        layout: QuickLauncherGeometry,
        landscape: Boolean,
    ) {
        quickLauncherRepository.updateQuickAppLauncherLayout(layout, landscape)
    }

    suspend fun updateClipboardSettings(transform: suspend (ClipboardSettings) -> ClipboardSettings) {
        stores._clipboardSettings.updateData { current -> transform(current).coerced() }
    }

    /** 记录一次成功的 Luno 触发应用启动（包名维度）。 */
    suspend fun recordAppLaunch(packageName: String) {
        appUsageRepository.recordLaunch(packageName)
    }

    /** 面板首开同步读一次快照。 */
    suspend fun getQuickAppSnapshot(): QuickAppSnapshot = stores.readQuickAppSnapshot()

    /**
     * 记一条剪贴板条目（去重置顶 + 只裁未固定项）。
     * 失败静默：历史是辅助数据，写盘失败不能影响复制/粘贴本身。
     *
     * 返回写入后的历史（失败时 null），调用方据此清理不再被引用的图片副本。
     */
    suspend fun recordClipboardEntry(
        entry: ClipboardEntry,
        maxEntries: Int,
    ): ClipboardHistory? = runCatching {
        stores._clipboardHistory.updateData { it.record(entry, System.currentTimeMillis(), maxEntries) }
    }.getOrNull()

    /** 原子改历史；返回写入后的值（失败时 null）。 */
    suspend fun updateClipboardHistory(
        transform: suspend (ClipboardHistory) -> ClipboardHistory,
    ): ClipboardHistory? = runCatching {
        stores._clipboardHistory.updateData(transform)
    }.getOrNull()

    // ---------- 记账域 ----------
    // 记账是应用内数据（配置写入语义），走 domain 门面写回；
    // 不走 Dispatcher / SurfaceDispatch（architecture §1.3 配置写入不是 Action）。
    // 存储是 Room（§11.5）：仓库惰性建库，主进程独占。

    val ledgerRepository: hunoia.luno.core.data.ledger.LedgerRepository by lazy {
        hunoia.luno.core.data.ledger.LedgerRepository.get(hunoia.luno.core.AppContext.get())
    }

    // ---------- 笔记域 ----------
    // 笔记是应用内数据（配置写入语义），走 domain 门面写回（architecture §1.3 / §11.7）。
    // 存储是独立 Room 库（notes.db）：仓库惰性建库，主进程独占，无跨进程写入。

    val notesRepository: hunoia.luno.core.data.notes.NotesRepository by lazy {
        hunoia.luno.core.data.notes.NotesRepository.get(hunoia.luno.core.AppContext.get())
    }

    // ---------- 统一记录项域 ----------
    // 打卡 / 步进 / 记数 / 随记的统一模型（Room，与记账 / 笔记共用库）：门面在 :feature:records 的 EntryCenter。

    val entriesRepository: hunoia.luno.core.data.entries.EntriesRepository by lazy {
        hunoia.luno.core.data.entries.EntriesRepository.get(hunoia.luno.core.AppContext.get())
    }

    // ---------- 电池历史域 ----------
    // 电量 / 功率采样是设备本地派生数据，不进备份；写入不走 Dispatcher（§1.3）。

    suspend fun getBatteryHistory(): BatteryHistory = stores._batteryHistory.data.first()

    /** 追加一条采样：同值去抖、7 天窗口与条数上限都在 [BatteryHistory.appended] 里收口。 */
    suspend fun appendBatterySample(sample: BatterySample) {
        // 面板打开时会与服务广播重复采样；先比对，同值直接跳过，避免无谓落盘。
        val current = stores._batteryHistory.data.first()
        if (current.appended(sample) == current) return
        stores._batteryHistory.updateData { it.appended(sample) }
    }

    // ---------- 代办域 ----------
    // 切换 / 增删改是应用内状态变更（配置写入），走 domain 门面写回；
    // 不走 Dispatcher / SurfaceDispatch（architecture §1.3 配置写入不是 Action）。

    suspend fun getTodoConfig(): TodoConfig = stores._todoConfig.data.first()

    suspend fun updateTodoConfig(transform: suspend (TodoConfig) -> TodoConfig) {
        stores._todoConfig.updateData(transform)
    }

    /** 切换完成态：done=true 记完成时刻。写后按配置的保留天数惰性裁剪已完成代办。 */
    suspend fun toggleTodo(
        todoId: String,
        done: Boolean,
    ) {
        updateTodoConfig {
            it
                .toggleTodo(todoId, done)
                .pruneDone(System.currentTimeMillis(), it.doneRetentionDays)
        }
    }

    suspend fun addTodo(todo: TodoItem) {
        updateTodoConfig { it.addTodo(todo) }
    }

    /** 按 [index] 插回（撤销删除按原位恢复）；下标越界由 [TodoConfig.addTodo] 收敛。 */
    suspend fun insertTodo(todo: TodoItem, index: Int) {
        updateTodoConfig { it.addTodo(todo, index) }
    }

    suspend fun updateTodo(todo: TodoItem) {
        updateTodoConfig { it.updateTodo(todo) }
    }

    /**
     * 删除代办，返回它在被删那份配置里的下标（`-1` = 不存在），供撤销条按原位插回。
     * 下标在同一个 transform 内取得，避免「先读下标、再删」被并发写入插队。
     */
    suspend fun deleteTodo(todoId: String): Int {
        var removedIndex = -1
        updateTodoConfig { current ->
            removedIndex = current.todos.indexOfFirst { it.id == todoId }
            current.deleteTodo(todoId)
        }
        return removedIndex
    }

    /** 设置已完成保留天数：降低档位时立即按新档裁剪，避免旧数据滞留。 */
    suspend fun setDoneRetentionDays(days: Int) {
        updateTodoConfig {
            val next = it.withDoneRetentionDays(days)
            next.pruneDone(System.currentTimeMillis(), next.doneRetentionDays)
        }
    }

    suspend fun clearDoneTodos() {
        updateTodoConfig { it.clearDone() }
    }

    /** 新建 / 更新待办组模板；新建时按上限拒绝，周期规则变化时重置自动生成锚点。 */
    suspend fun upsertGroupTemplate(template: TodoGroupTemplate) {
        val today = epochDayOf(System.currentTimeMillis())
        updateTodoConfig { it.upsertGroupTemplate(template, today) }
    }

    suspend fun deleteGroupTemplate(id: String) {
        updateTodoConfig { it.deleteGroupTemplate(id) }
    }

    suspend fun moveGroupTemplate(id: String, delta: Int) {
        updateTodoConfig { it.moveGroupTemplate(id, delta) }
    }

    /** 手动把组模板一键实例化进待办；返回组实例 id（模板不存在 / 空模板返回 null）。 */
    suspend fun addTodoGroup(templateId: String): String? {
        val now = System.currentTimeMillis()
        val runId = java.util.UUID.randomUUID().toString()
        var added = false
        updateTodoConfig { current ->
            val template = current.groupTemplateById(templateId) ?: return@updateTodoConfig current
            val next = current.addTodoGroup(template, runId, now)
            added = next != current
            next
        }
        return runId.takeIf { added }
    }

    /** 删除整张组卡，返回首项下标与被删子项（供撤销按原位插回）。 */
    suspend fun deleteGroupRun(runId: String): TodoGroupRemoval {
        var removal = TodoGroupRemoval(index = -1, items = emptyList())
        updateTodoConfig { current ->
            val (next, removed) = current.deleteGroupRun(runId)
            removal = removed
            next
        }
        return removal
    }

    /** 按原位插回一批待办（撤销整卡删除）。 */
    suspend fun insertTodos(todos: List<TodoItem>, index: Int) {
        updateTodoConfig { it.insertTodos(todos, index) }
    }

    /** 整组完成：返回本次由未完成变为完成的子项 id（撤销只恢复这些）。 */
    suspend fun completeGroupRun(runId: String, completedAt: Long = System.currentTimeMillis()): List<String> {
        var completedIds: List<String> = emptyList()
        updateTodoConfig { current ->
            val result = current.completeGroupRun(runId, completedAt)
            completedIds = result.completedIds
            result.config.pruneDone(System.currentTimeMillis(), current.doneRetentionDays)
        }
        return completedIds
    }

    /** 批量设置完成态（整组完成撤销 / 恢复未完成用），写后按保留天数惰性裁剪。 */
    suspend fun setTodosDone(todoIds: Set<String>, done: Boolean) {
        if (todoIds.isEmpty()) return
        val now = System.currentTimeMillis()
        updateTodoConfig { current ->
            current.setTodosDone(todoIds, done, now).pruneDone(now, current.doneRetentionDays)
        }
    }

    /**
     * 周期组到期生成（原子读改写）：返回写入后的最新配置。
     * 无到期模板时不产生写盘（结果与当前相等，DataStore 仍按 updateData 语义处理）。
     */
    suspend fun generateDueTodoGroups(todayEpochDay: Long, nowMillis: Long): TodoConfig {
        val current = stores._todoConfig.data.first()
        if (current.generateDueGroups(todayEpochDay, nowMillis) == current) return current
        var result = current
        updateTodoConfig { latest ->
            val next = latest.generateDueGroups(todayEpochDay, nowMillis)
            result = next
            next
        }
        return result
    }

    /** 待办提醒镜像到系统日历：开关。 */
    suspend fun setCalendarSyncEnabled(enabled: Boolean) {
        updateTodoConfig { it.copy(calendarSyncEnabled = enabled) }
    }

    /** 待办提醒 ↔ 日历镜像的提醒归属（双提醒 / 仅 Luno / 仅日历）。 */
    suspend fun setCalendarReminderMode(mode: CalendarReminderMode) {
        updateTodoConfig { it.copy(calendarReminderMode = mode) }
    }

    /** 日历提醒提前量（分钟，0 = 准时）。 */
    suspend fun setCalendarReminderLeadMinutes(minutes: Int) {
        updateTodoConfig { it.copy(calendarReminderLeadMinutes = minutes.coerceIn(0, 1440)) }
    }

    /** 冲突策略：待办为准 / 日历为准。 */
    suspend fun setCalendarConflictPolicy(policy: CalendarConflictPolicy) {
        updateTodoConfig { it.copy(calendarConflictPolicy = policy) }
    }

    /** 记录中心展示系统日历日程：开关。 */
    suspend fun setCalendarAgendaEnabled(enabled: Boolean) {
        updateTodoConfig { it.copy(calendarAgendaEnabled = enabled) }
    }

    /**
     * 回写派生快照（不含任何用户配置）。内容没变就不写：预热每次都重扫，结果通常
     * 与上次一致，而一次全量序列化 + 写盘远贵于内存里的 DataStore 读。
     */
    suspend fun writeQuickAppSnapshot(snapshot: QuickAppSnapshot) {
        val current = runCatching { stores.readQuickAppSnapshot() }.getOrNull()
        if (current == snapshot) return
        stores._quickAppSnapshot.updateData { snapshot }
    }
}
