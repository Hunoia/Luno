package hunoia.luno.config.backup

import hunoia.luno.config.model.Backup
import hunoia.luno.config.model.BackupDomain
import hunoia.luno.config.model.BackupVersions

/**
 * 单域描述符：一个备份域需要的全部语义。
 *
 * 备份核心只负责「整机全量 + 按域导入/导出」的流程；某域包含哪些段、
 * Schema 版本、单域大小上限与导入校验，都由域自己声明。
 */
interface BackupDomainSpec {
    val domain: BackupDomain

    /** 本实现能解析的最高 Schema 版本；备份里更高即拒绝导入。 */
    val schemaVersion: Int

    /**
     * 本实现能解析的最低 Schema 版本；备份里更低即拒绝导入。
     *
     * 只在「该域已经不再保留迁移代码」时抬高（1.7 起不写旧数据兼容）：读不回来的旧格式
     * 明确拒收，而不是导入后静默丢字段。未携带该域的旧备份不参与下限判断。
     */
    val minSchemaVersion: Int get() = 0

    /** 单域导出文件上限（字节）。 */
    val maxExportBytes: Long

    /** 从整机快照里挑出该域的段。 */
    fun snapshot(full: Backup): Backup

    /** 该域的段是否全部为空。 */
    fun isEmpty(backup: Backup): Boolean

    /** 导入前校验；返回 null 表示通过，否则返回失败原因。 */
    fun validate(backup: Backup): String?
}

/**
 * 备份域注册表：新增备份域时注册一个 [BackupDomainSpec]，不修改备份核心的分发逻辑。
 *
 * 注册只做聚合与唯一性校验；重复注册在启动期直接失败。
 */
object BackupDomainRegistry {

    private val handlers = LinkedHashMap<BackupDomain, BackupDomainSpec>()

    fun register(spec: BackupDomainSpec) {
        require(!handlers.containsKey(spec.domain)) { "duplicate backup domain: ${spec.domain}" }
        require(spec.schemaVersion > 0) { "backup domain schemaVersion must be positive: ${spec.domain}" }
        require(spec.minSchemaVersion in 0..spec.schemaVersion) {
            "backup domain minSchemaVersion must be in 0..schemaVersion: ${spec.domain}"
        }
        require(spec.maxExportBytes > 0) { "backup domain maxExportBytes must be positive: ${spec.domain}" }
        handlers[spec.domain] = spec
    }

    fun spec(domain: BackupDomain): BackupDomainSpec {
        ensureBuiltins()
        return handlers[domain]
            ?: throw IllegalArgumentException("backup domain not registered: $domain")
    }

    fun snapshot(full: Backup, domain: BackupDomain): Backup = spec(domain).snapshot(full)

    fun schemaVersion(domain: BackupDomain): Int = spec(domain).schemaVersion

    fun maxExportBytes(domain: BackupDomain): Long = spec(domain).maxExportBytes

    /** 导入校验：格式版本、未知域（旧实现读到新域）与域内校验失败都返回原因。 */
    fun validate(backup: Backup, domain: BackupDomain): String? {
        if (backup.backupFormatVersion > BackupVersions.FORMAT) {
            return "backup format ${backup.backupFormatVersion} comes from a newer app version"
        }
        val spec = spec(domain)
        return spec.validate(backup)
    }

    /** 整机备份的版本判定：逐域读取注册的 Schema 版本，不在备份核心写死。 */
    fun isSupported(backup: Backup): Boolean {
        if (backup.backupFormatVersion > BackupVersions.FORMAT) return false
        ensureBuiltins()
        return handlers.values.all { spec ->
            val version = backup.schemaVersionOf(spec.domain)
            // 未携带该域的旧备份（版本字段是默认值 1）不做下限判断：缺段是合法形态。
            version <= spec.schemaVersion &&
                (spec.isEmpty(backup) || version >= spec.minSchemaVersion)
        }
    }

    fun contains(domain: BackupDomain): Boolean {
        ensureBuiltins()
        return handlers.containsKey(domain)
    }

    /** 整机快照是否为空：逐域读取注册的 `isEmpty`，避免备份核心再维护一份段列表。 */
    fun isEmpty(backup: Backup): Boolean {
        ensureBuiltins()
        return handlers.values.all { it.isEmpty(backup) }
    }

    /**
     * 恢复后逐域比对，返回内容不一致的域。
     *
     * 只比备份里**实际携带**的域：旧备份不含后来新增的域（例如趋势之前的备份没有
     * `TREND`），restore 的语义是「保留本机现有数据」而非清空；拿空投影去比对会把
     * 合法恢复误判成失败。
     */
    fun mismatchedAfterRestore(backup: Backup, restored: Backup): List<BackupDomain> {
        ensureBuiltins()
        return handlers.values.mapNotNull { spec ->
            val expected = spec.snapshot(backup)
            if (spec.isEmpty(expected)) return@mapNotNull null
            val actual = spec.snapshot(restored)
            // 版本号只是备份文件元信息，恢复不写回配置；旧格式备份恢复后版本必然不同，
            // 不能把它当内容不一致。
            spec.domain.takeIf {
                expected.withoutVersionMetadata() != actual.withoutVersionMetadata()
            }
        }
    }

    private fun ensureBuiltins() = BuiltinBackupDomains.ensure()
}

/** 备份里某域的 Schema 版本字段。新增域只需在注册表登记并在 [Backup] 里加字段。 */
internal fun Backup.schemaVersionOf(domain: BackupDomain): Int = when (domain) {
    BackupDomain.GESTURE -> gestureSchemaVersion
    BackupDomain.TUNE -> tuneSchemaVersion
    BackupDomain.ACTION -> actionSchemaVersion
    BackupDomain.SEARCH -> searchSchemaVersion
    BackupDomain.HABIT -> habitSchemaVersion
    BackupDomain.TODO -> todoSchemaVersion
    BackupDomain.ANNOTATE -> annotateSchemaVersion
    BackupDomain.CLIPBOARD -> clipboardSchemaVersion
    BackupDomain.APP_CONTROL -> appControlSchemaVersion
    BackupDomain.TREND -> trendSchemaVersion
    BackupDomain.LEDGER -> ledgerSchemaVersion
}

/** 去掉版本元信息，只留各域内容；用于恢复后的内容比对。 */
private fun Backup.withoutVersionMetadata(): Backup = copy(
    backupFormatVersion = 0,
    gestureSchemaVersion = 0,
    tuneSchemaVersion = 0,
    actionSchemaVersion = 0,
    searchSchemaVersion = 0,
    habitSchemaVersion = 0,
    todoSchemaVersion = 0,
    annotateSchemaVersion = 0,
    clipboardSchemaVersion = 0,
    appControlSchemaVersion = 0,
    trendSchemaVersion = 0,
    ledgerSchemaVersion = 0,
)

/** 内置备份域：按语义分组的全部可备份配置。 */
internal object BuiltinBackupDomains {

    private var installed = false

    @Synchronized
    fun ensure() {
        if (installed) return
        install()
        installed = true
    }

    private fun install() {
        register(
            domain = BackupDomain.GESTURE,
            schemaVersion = BackupVersions.GESTURE,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    gestureSchemaVersion = full.gestureSchemaVersion,
                    initialSettings = full.initialSettings,
                    gestureSettings = full.gestureSettings,
                    gestureButtons = full.gestureButtons,
                    globalGesture = full.globalGesture,
                    subGestureSettings = full.subGestureSettings,
                )
            },
            isEmpty = {
                it.initialSettings == null &&
                    it.gestureSettings == null &&
                    it.gestureButtons == null &&
                    it.globalGesture == null &&
                    it.subGestureSettings == null
            },
        )
        register(
            domain = BackupDomain.TUNE,
            schemaVersion = BackupVersions.TUNE,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    tuneSchemaVersion = full.tuneSchemaVersion,
                    advancedSettings = full.advancedSettings,
                )
            },
            isEmpty = { it.advancedSettings == null },
        )
        register(
            domain = BackupDomain.ACTION,
            schemaVersion = BackupVersions.ACTION,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    actionSchemaVersion = full.actionSchemaVersion,
                    actionSettings = full.actionSettings,
                    actionLibrarySettings = full.actionLibrarySettings,
                )
            },
            isEmpty = { it.actionSettings == null && it.actionLibrarySettings == null },
        )
        register(
            domain = BackupDomain.SEARCH,
            schemaVersion = BackupVersions.SEARCH,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    searchSchemaVersion = full.searchSchemaVersion,
                    quickAppLauncherSettings = full.quickAppLauncherSettings,
                    quickSearchSettings = full.quickSearchSettings,
                )
            },
            isEmpty = { it.quickAppLauncherSettings == null && it.quickSearchSettings == null },
        )
        register(
            domain = BackupDomain.HABIT,
            schemaVersion = BackupVersions.HABIT,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    habitSchemaVersion = full.habitSchemaVersion,
                    habitConfig = full.habitConfig,
                )
            },
            isEmpty = { it.habitConfig == null },
        )
        register(
            domain = BackupDomain.TODO,
            schemaVersion = BackupVersions.TODO,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    todoSchemaVersion = full.todoSchemaVersion,
                    todoConfig = full.todoConfig,
                )
            },
            isEmpty = { it.todoConfig == null },
        )
        register(
            domain = BackupDomain.ANNOTATE,
            schemaVersion = BackupVersions.ANNOTATE,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    annotateSchemaVersion = full.annotateSchemaVersion,
                    annotateSettings = full.annotateSettings,
                )
            },
            isEmpty = { it.annotateSettings?.isEmpty() != false },
        )
        register(
            domain = BackupDomain.CLIPBOARD,
            schemaVersion = BackupVersions.CLIPBOARD,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    clipboardSchemaVersion = full.clipboardSchemaVersion,
                    clipboardSettings = full.clipboardSettings,
                    clipboardPinned = full.clipboardPinned,
                )
            },
            isEmpty = { it.clipboardSettings == null && it.clipboardPinned.isNullOrEmpty() },
        )
        register(
            domain = BackupDomain.APP_CONTROL,
            schemaVersion = BackupVersions.APP_CONTROL,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    appControlSchemaVersion = full.appControlSchemaVersion,
                    appControlSettings = full.appControlSettings,
                )
            },
            isEmpty = { it.appControlSettings?.isEmpty() != false },
        )
        register(
            domain = BackupDomain.TREND,
            schemaVersion = BackupVersions.TREND,
            minSchemaVersion = BackupVersions.TREND,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    trendSchemaVersion = full.trendSchemaVersion,
                    trendConfig = full.trendConfig,
                )
            },
            isEmpty = { it.trendConfig == null },
            maxExportBytes = 32L * 1024 * 1024,
        )
        register(
            domain = BackupDomain.LEDGER,
            schemaVersion = BackupVersions.LEDGER,
            minSchemaVersion = BackupVersions.LEDGER,
            snapshot = { full ->
                Backup(
                    backupFormatVersion = full.backupFormatVersion,
                    ledgerSchemaVersion = full.ledgerSchemaVersion,
                    ledgerConfig = full.ledgerConfig,
                )
            },
            isEmpty = { it.ledgerConfig == null },
            // 记账域 v2 换成账户体系（支付方式并入账户、条目加账户/转账字段），
            // 旧 v1 备份的 `PAYMENT` 枚举与 `paymentMethodId` 无法读入新模型；
            // 明确拒绝而不是「导入后静默丢一半」。
            // 记账条目是用户数据，上限比照趋势域（5–20 条/天，多年 ≈ 数 MB JSON）。
            maxExportBytes = 32L * 1024 * 1024,
        )
    }

    private fun register(
        domain: BackupDomain,
        schemaVersion: Int,
        snapshot: (Backup) -> Backup,
        isEmpty: (Backup) -> Boolean,
        minSchemaVersion: Int = 0,
        maxExportBytes: Long = DefaultMaxExportBytes,
    ) {
        BackupDomainRegistry.register(
            object : BackupDomainSpec {
                override val domain: BackupDomain = domain
                override val schemaVersion: Int = schemaVersion
                override val minSchemaVersion: Int = minSchemaVersion
                override val maxExportBytes: Long = maxExportBytes
                override fun snapshot(full: Backup): Backup = snapshot(full)
                override fun isEmpty(backup: Backup): Boolean = isEmpty(backup)
                override fun validate(backup: Backup): String? = when {
                    backup.schemaVersionOf(domain) > schemaVersion ->
                        "domain $domain comes from a newer app version"

                    isEmpty(backup) -> "domain $domain contains no settings"

                    backup.schemaVersionOf(domain) < minSchemaVersion ->
                        "domain $domain is from an older schema; export it again with the current version"

                    else -> null
                }
            },
        )
    }
}

/** 默认单域导出上限，与整机备份保持一致。 */
internal const val DefaultMaxExportBytes = 8L * 1024 * 1024
