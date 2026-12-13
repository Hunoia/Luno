package hunoia.luno.config.model.data

import androidx.annotation.Keep
import androidx.annotation.StringRes
import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.records.HabitConfig
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.NoteConfig
import hunoia.luno.config.model.records.TodoConfig
import hunoia.luno.config.model.records.TrendConfig
import hunoia.luno.core.data.R
import hunoia.luno.core.domain.ActionLibrarySettings
import kotlinx.serialization.Serializable

/**
 * 备份格式版本与各域 Schema 版本（改某域模型只升对应域版本，不动备份格式）。
 *
 * 1.7 起不再为旧版本写迁移：旧备份照样导入，旧字段由 `ignoreUnknownKeys` 丢弃、缺字段回默认；
 * 不做「按版本拒收旧备份」——拒收会让同一份备份里其它仍能读的域也一起恢复不了。
 * `BackupVersions` 只在**新版本备份导入旧 app** 时作为上界闸：版本更高的域跳过并告知用户
 * （见 `RestorePlan`），不连累同机其它域。
 */
object BackupVersions {
    const val FORMAT = 3
    const val GESTURE = 1
    const val TUNE = 1

    /**
     * 3：`linkDispatch` 与 `floatBall.clipboardBall.rules` 两张规则表并入 `recognition`。
     * 旧备份里的规则读不回来，按 §11.2 静默丢弃、对应字段回默认，不拒整份备份。
     *
     * 4：通知胶囊到达动效从「单选 `effect`」改为「四个类目块（边缘 / 粒子 / 胶囊 / 球心·全屏）」，
     * 旧字段语义整体漂移，同样丢弃、回默认，不拒整份备份。
     */
    const val ACTION = 4
    const val SEARCH = 1
    const val HABIT = 2

    /** 2：待办提醒（`TodoItem.reminder`）与全局推迟时长（`TodoConfig.reminderSnoozeMinutes`）。 */
    const val TODO = 2
    const val ANNOTATE = 1

    /** 2：剪贴板设置增加悬浮窗（位置 / 缩放 / 透明度）。 */
    const val CLIPBOARD = 2
    const val APP_CONTROL = 1

    /**
     * 2：趋势从「槽位 + 单公式」升级为「测量字段 + 派生字段」，记录值从列表改为字段映射。
     *
     * v1 的读时惰性归一化已删除（1.7 起不写旧数据兼容）：v1 备份不拒整份，只是旧字段读不回来，
     * 指标 / 记录会落成「有指标、没有字段值」的空壳（该域回默认），其它域照常恢复。
     */
    const val TREND = 2

    /** 2：记账域改为账户体系（账户 + 期初余额 + 转账 + 识别来源键）。开发期重建。 */
    const val LEDGER = 2

    /** 1：笔记域（标题 + 正文纯文本，Room 存储，删除走归档）。 */
    const val NOTES = 1
}

/**
 * 备份域：整机备份含全部，单域导出一次一域。
 *
 * 域只承担两件事：**版本语义**（`*SchemaVersion`）与**给用户看的名字**（[labelRes]）。
 * 域包含哪些段由备份段表声明，不在这里维护。
 */
enum class BackupDomain(
    @param:StringRes val labelRes: Int,
) {
    GESTURE(R.string.backup_domain_gesture),
    TUNE(R.string.backup_domain_tune),
    ACTION(R.string.backup_domain_action),
    SEARCH(R.string.backup_domain_search),
    HABIT(R.string.backup_domain_habit),
    TODO(R.string.backup_domain_todo),
    ANNOTATE(R.string.backup_domain_annotate),
    CLIPBOARD(R.string.backup_domain_clipboard),
    APP_CONTROL(R.string.backup_domain_app_control),
    TREND(R.string.backup_domain_trend),
    LEDGER(R.string.backup_domain_ledger),
    NOTES(R.string.backup_domain_notes),
}

@Serializable
@Keep
data class Backup(
    /** 老备份无此字段，解码默认为 1（前版本时代）。 */
    val backupFormatVersion: Int = 1,
    val gestureSchemaVersion: Int = 1,
    val tuneSchemaVersion: Int = 1,
    val actionSchemaVersion: Int = 1,
    val searchSchemaVersion: Int = 1,
    val habitSchemaVersion: Int = 1,
    val todoSchemaVersion: Int = 1,
    val annotateSchemaVersion: Int = 1,
    val clipboardSchemaVersion: Int = 1,
    val appControlSchemaVersion: Int = 1,
    val trendSchemaVersion: Int = 1,
    val ledgerSchemaVersion: Int = 1,
    val notesSchemaVersion: Int = 1,
    val initialSettings: InitialSettings? = null,
    val advancedSettings: AdvancedSettings? = null,
    val gestureSettings: GestureSettings? = null,
    val actionSettings: ActionSettings? = null,
    val gestureButtons: List<GestureButton>? = null,
    /** 识别区（全屏手势）：随手势域备份。 */
    val globalGesture: GlobalGestureSettings? = null,
    val quickAppLauncherSettings: QuickAppLauncherSettings? = null,
    val subGestureSettings: SubGestureSettings? = null,
    val actionLibrarySettings: ActionLibrarySettings? = null,
    val quickSearchSettings: QuickSearchSettings? = null,
    val habitConfig: HabitConfig? = null,
    val todoConfig: TodoConfig? = null,
    val annotateSettings: AnnotateSettings? = null,
    /** 剪贴板设置（记录开关 / 未固定上限）：随备份走。 */
    val clipboardSettings: ClipboardSettings? = null,
    /** 仅固定项：普通历史与图片是设备本地派生数据，刻意不进备份。 */
    val clipboardPinned: List<ClipboardEntry>? = null,
    /** 应用冻结：一键冻结名单。当前哪些包被禁用是系统状态，刻意不进备份。 */
    val appControlSettings: AppControlSettings? = null,
    /** 趋势记录：指标定义 + 数值时间序列。 */
    val trendConfig: TrendConfig? = null,
    /** 记账：分类/账户定义 + 条目（Room 存储，§11.5）。 */
    val ledgerConfig: LedgerConfig? = null,
    /** 笔记：标题 + 正文（Room 存储，§11.7）。 */
    val notesConfig: NoteConfig? = null,
)
