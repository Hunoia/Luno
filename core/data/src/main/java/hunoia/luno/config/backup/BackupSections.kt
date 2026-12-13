package hunoia.luno.config.backup

import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.data.AnnotateSettings
import hunoia.luno.config.model.data.AppControlSettings
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GlobalGestureSettings
import hunoia.luno.config.model.data.SubGestureSettings
import hunoia.luno.config.model.mergePinned
import hunoia.luno.config.model.records.HabitConfig
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.NoteConfig
import hunoia.luno.config.model.records.TodoConfig
import hunoia.luno.config.model.records.TrendConfig
import hunoia.luno.config.model.withUniqueEngineTriggers
import hunoia.luno.config.store.SettingsStores
import hunoia.luno.core.data.ledger.LedgerRepository
import hunoia.luno.core.data.notes.NotesRepository
import hunoia.luno.core.domain.ActionLibrarySettings
import hunoia.luno.core.domain.JsonSerializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement

/**
 * 备份段描述符：**一个 [Backup] 字段 = 一个 DataStore 文件 = 解码与写入的最小单位**。
 *
 * 之前「`Backup` 字段 / 解码 / 写入」是三份各自维护的清单，加一个备份字段要改三处，
 * 漏一处只在运行时表现为「恢复后没生效」。合成这张表后：
 *
 * - 解码：坏一段只丢该段（见 [BackupCodec]），不连累其它段；
 * - 写入：`ConfigBackupRepository.writeAll` 遍历本表，不再手写 20 条 `launch`；
 * - 门禁：`BackupSectionsTest` 断言表与 `Backup.serializer()` 的字段集合双向相等。
 *
 * 域（[BackupDomain]）只管版本语义与 UI 文案，不承担段清单。
 */
internal class BackupSection<T : Any>(
    /** 与 [Backup] 属性同名，门禁据此双向比对。 */
    val key: String,
    val domain: BackupDomain,
    private val serializer: KSerializer<T>,
    private val read: (Backup) -> T?,
    private val write: (Backup, T?) -> Backup,
    /** 落库前的读时归一化（旧备份缺字段 / 标识重复）。 */
    private val normalize: (T) -> T = { it },
    private val persist: suspend (BackupWriteContext, T) -> Unit,
) {
    fun readFrom(backup: Backup): T? = read(backup)

    /** 把 [source] 的这一段搬到 [target]（按域投影快照用）。 */
    fun applyTo(target: Backup, source: Backup): Backup = write(target, read(source))

    fun clearIn(backup: Backup): Backup = write(backup, null)

    /** 该段能否被当前模型解出；失败即「语义已变 / 写坏了」，由 codec 记为不可读。 */
    fun decode(element: JsonElement): T? = runCatching { JsonSerializer.globalJson.decodeFromJsonElement(serializer, element) }.getOrNull()

    suspend fun persistFrom(context: BackupWriteContext, backup: Backup) {
        val value = read(backup) ?: return
        persist(context, normalize(value))
    }
}

/** 段写入所需的外部依赖：DataStore 与记账 / 笔记的 Room 仓库。 */
internal class BackupWriteContext(
    val stores: SettingsStores,
    val ledger: LedgerRepository,
    val notes: NotesRepository,
)

internal object BackupSections {
    val all: List<BackupSection<*>> =
        listOf(
            BackupSection(
                key = "initialSettings",
                domain = BackupDomain.GESTURE,
                serializer = InitialSettings.serializer(),
                read = { it.initialSettings },
                write = { backup, value -> backup.copy(initialSettings = value) },
                persist = { context, value -> context.stores._initialSettings.updateData { value } },
            ),
            BackupSection(
                key = "advancedSettings",
                domain = BackupDomain.TUNE,
                serializer = AdvancedSettings.serializer(),
                read = { it.advancedSettings },
                write = { backup, value -> backup.copy(advancedSettings = value) },
                persist = { context, value -> context.stores._advancedSettings.updateData { value } },
            ),
            BackupSection(
                key = "gestureSettings",
                domain = BackupDomain.GESTURE,
                serializer = GestureSettings.serializer(),
                read = { it.gestureSettings },
                write = { backup, value -> backup.copy(gestureSettings = value) },
                persist = { context, value -> context.stores._gestureSettings.updateData { value } },
            ),
            BackupSection(
                key = "actionSettings",
                domain = BackupDomain.ACTION,
                serializer = ActionSettings.serializer(),
                read = { it.actionSettings },
                write = { backup, value -> backup.copy(actionSettings = value) },
                persist = { context, value -> context.stores._actionSettings.updateData { value } },
            ),
            BackupSection(
                key = "gestureButtons",
                domain = BackupDomain.GESTURE,
                serializer = ListSerializer(GestureButton.serializer()),
                read = { it.gestureButtons },
                write = { backup, value -> backup.copy(gestureButtons = value) },
                persist = { context, value -> context.stores._gestureButtons.updateData { value } },
            ),
            BackupSection(
                key = "globalGesture",
                domain = BackupDomain.GESTURE,
                serializer = GlobalGestureSettings.serializer(),
                read = { it.globalGesture },
                write = { backup, value -> backup.copy(globalGesture = value) },
                persist = { context, value -> context.stores._globalGesture.updateData { value } },
            ),
            BackupSection(
                key = "quickAppLauncherSettings",
                domain = BackupDomain.SEARCH,
                serializer = QuickAppLauncherSettings.serializer(),
                read = { it.quickAppLauncherSettings },
                write = { backup, value -> backup.copy(quickAppLauncherSettings = value) },
                persist = { context, value -> context.stores._quickAppLauncherSettings.updateData { value } },
            ),
            BackupSection(
                key = "subGestureSettings",
                domain = BackupDomain.GESTURE,
                serializer = SubGestureSettings.serializer(),
                read = { it.subGestureSettings },
                write = { backup, value -> backup.copy(subGestureSettings = value) },
                persist = { context, value -> context.stores._subGestureSettings.updateData { value } },
            ),
            BackupSection(
                key = "actionLibrarySettings",
                domain = BackupDomain.ACTION,
                serializer = ActionLibrarySettings.serializer(),
                read = { it.actionLibrarySettings },
                write = { backup, value -> backup.copy(actionLibrarySettings = value) },
                persist = { context, value -> context.stores._actionLibrarySettings.updateData { value } },
            ),
            // 恢复的搜索设置先归一化：旧备份缺引擎 id / 标识重复，落库前补齐，
            // 否则顺序、隐藏、打开方式覆盖会指向不存在的引擎。
            BackupSection(
                key = "quickSearchSettings",
                domain = BackupDomain.SEARCH,
                serializer = QuickSearchSettings.serializer(),
                read = { it.quickSearchSettings },
                write = { backup, value -> backup.copy(quickSearchSettings = value) },
                normalize = { it.withUniqueEngineTriggers() },
                persist = { context, value -> context.stores._quickSearchSettings.updateData { value } },
            ),
            BackupSection(
                key = "habitConfig",
                domain = BackupDomain.HABIT,
                serializer = HabitConfig.serializer(),
                read = { it.habitConfig },
                write = { backup, value -> backup.copy(habitConfig = value) },
                persist = { context, value -> context.stores._habitConfig.updateData { value } },
            ),
            BackupSection(
                key = "todoConfig",
                domain = BackupDomain.TODO,
                serializer = TodoConfig.serializer(),
                read = { it.todoConfig },
                write = { backup, value -> backup.copy(todoConfig = value) },
                persist = { context, value -> context.stores._todoConfig.updateData { value } },
            ),
            BackupSection(
                key = "annotateSettings",
                domain = BackupDomain.ANNOTATE,
                serializer = AnnotateSettings.serializer(),
                read = { it.annotateSettings },
                write = { backup, value -> backup.copy(annotateSettings = value) },
                persist = { context, value -> context.stores._annotateSettings.updateData { value } },
            ),
            BackupSection(
                key = "clipboardSettings",
                domain = BackupDomain.CLIPBOARD,
                serializer = ClipboardSettings.serializer(),
                read = { it.clipboardSettings },
                write = { backup, value -> backup.copy(clipboardSettings = value) },
                normalize = { it.coerced() },
                persist = { context, value -> context.stores._clipboardSettings.updateData { value } },
            ),
            // 固定项合并而不是覆盖：备份里的固定项是用户资产，不能顺手抹掉本机现有历史。
            BackupSection(
                key = "clipboardPinned",
                domain = BackupDomain.CLIPBOARD,
                serializer = ListSerializer(ClipboardEntry.serializer()),
                read = { it.clipboardPinned },
                write = { backup, value -> backup.copy(clipboardPinned = value) },
                persist = { context, value -> context.stores._clipboardHistory.updateData { it.mergePinned(value) } },
            ),
            BackupSection(
                key = "appControlSettings",
                domain = BackupDomain.APP_CONTROL,
                serializer = AppControlSettings.serializer(),
                read = { it.appControlSettings },
                write = { backup, value -> backup.copy(appControlSettings = value) },
                persist = { context, value -> context.stores._appControlSettings.updateData { value } },
            ),
            BackupSection(
                key = "trendConfig",
                domain = BackupDomain.TREND,
                serializer = TrendConfig.serializer(),
                read = { it.trendConfig },
                write = { backup, value -> backup.copy(trendConfig = value) },
                persist = { context, value -> context.stores._trendConfig.updateData { value } },
            ),
            // 记账恢复是 Room 整域覆盖；空域跳过（旧备份没有 LEDGER 段 = 保留本机数据）。
            BackupSection(
                key = "ledgerConfig",
                domain = BackupDomain.LEDGER,
                serializer = LedgerConfig.serializer(),
                read = { it.ledgerConfig },
                write = { backup, value -> backup.copy(ledgerConfig = value) },
                persist = { context, value -> context.ledger.replaceAll(value) },
            ),
            // 笔记恢复是 Room 整域覆盖；旧备份没有 NOTES 段 = 保留本机数据。
            BackupSection(
                key = "notesConfig",
                domain = BackupDomain.NOTES,
                serializer = NoteConfig.serializer(),
                read = { it.notesConfig },
                write = { backup, value -> backup.copy(notesConfig = value) },
                persist = { context, value -> context.notes.replaceAll(value) },
            ),
        )

    private val byDomain = all.groupBy { it.domain }

    fun sectionsOf(domain: BackupDomain): List<BackupSection<*>> = byDomain[domain].orEmpty()

    /** 按域投影：只留该域的段，其余内容置空（版本元信息原样保留）。 */
    fun snapshotOf(domain: BackupDomain, full: Backup): Backup = all.fold(full) { acc, section ->
        if (section.domain == domain) acc else section.clearIn(acc)
    }
}
