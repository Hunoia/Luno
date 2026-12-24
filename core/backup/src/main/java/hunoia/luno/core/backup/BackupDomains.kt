package hunoia.luno.core.backup

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.model.data.BackupVersions

/**
 * 单域描述符：一个备份域需要的全部语义。
 *
 * 备份核心只负责「整机全量 + 按域导入/导出」的流程；某域的 Schema 版本、
 * 单域大小上限与空域判定由域自己声明，**段清单由 [BackupSections] 唯一维护**。
 */
interface BackupDomainSpec {
    val domain: BackupDomain

    /** 本实现能解析的最高 Schema 版本；备份里更高即跳过该域。 */
    val schemaVersion: Int

    /** 单域导出文件上限（字节）。 */
    val maxExportBytes: Long

    /** 该域的段是否全部为空。 */
    fun isEmpty(backup: Backup): Boolean

    /** 从整机快照里挑出该域的段。 */
    fun snapshot(full: Backup): Backup = BackupSections.snapshotOf(domain, full)
}

/**
 * 备份域注册表：新增备份域时注册一个 [BackupDomainSpec]，不修改备份核心的分发逻辑。
 *
 * 注册只做聚合与唯一性校验；重复注册、没有段的域在启动期直接失败。
 */
object BackupDomainRegistry {

    private val handlers = LinkedHashMap<BackupDomain, BackupDomainSpec>()

    fun register(spec: BackupDomainSpec) {
        require(!handlers.containsKey(spec.domain)) { "duplicate backup domain: ${spec.domain}" }
        require(spec.schemaVersion > 0) { "backup domain schemaVersion must be positive: ${spec.domain}" }
        require(spec.maxExportBytes > 0) { "backup domain maxExportBytes must be positive: ${spec.domain}" }
        require(BackupSections.sectionsOf(spec.domain).isNotEmpty()) {
            "backup domain ${spec.domain} has no backup section"
        }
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

    fun contains(domain: BackupDomain): Boolean {
        ensureBuiltins()
        return handlers.containsKey(domain)
    }

    /**
     * 恢复可行性判定（precheck / 整机恢复 / 单域导入共用这一个入口）。
     *
     * - 格式版本更高：整份不可信，所有非空域都跳过；
     * - 域版本更高：该域数据形状未知，整域跳过（保留本机原值）；
     * - 段读不回来（[unreadable]）：该段已被 [BackupCodec] 置空，这里只负责报告；
     * - 空域不报告——没有内容可丢。
     *
     * 跳过的域**必须**由调用方告知用户：跳过不是删除本机数据，但备份里的那部分确实没回来。
     */
    fun plan(
        backup: Backup,
        unreadable: Set<BackupDomain> = emptySet(),
    ): RestorePlan {
        ensureBuiltins()
        val formatTooNew = backup.backupFormatVersion > BackupVersions.FORMAT
        var allowed = backup
        val skipped = mutableListOf<RestoreSkip>()
        handlers.forEach { (domain, spec) ->
            // 坏段已被 BackupCodec 剪掉：单段域剪完就是空域，但 unreadable 里记录了它，
            // 必须继续报告跳过，不能当「空域」静默吞掉（§11.2 跳过必须告知）。
            if (spec.isEmpty(allowed) && domain !in unreadable) return@forEach
            when {
                formatTooNew || backup.schemaVersionOf(domain) > spec.schemaVersion -> {
                    skipped += RestoreSkip(domain, RestoreSkipReason.VersionTooNew)
                    allowed = allowed.withoutDomain(domain)
                }

                domain in unreadable -> skipped += RestoreSkip(domain, RestoreSkipReason.Unreadable)

                else -> Unit
            }
        }
        return RestorePlan(allowed, skipped)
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
     * `TREND` 等后来删除的域），restore 的语义是「保留本机现有数据」而非清空；拿空投影去比对会把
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
            // CLIPBOARD 的固定项按设计是「合并进本机历史」而不是覆盖：只要求备份里的固定
            // 文本都出现在恢复结果中，不能拿 data class 全等（本机原有固定项/id 不同会误报）。
            val matches =
                if (spec.domain == BackupDomain.CLIPBOARD) {
                    clipboardRestoredMatches(expected, actual)
                } else {
                    expected.withoutVersionMetadata() == actual.withoutVersionMetadata()
                }
            spec.domain.takeIf { !matches }
        }
    }

    private fun clipboardRestoredMatches(expected: Backup, actual: Backup): Boolean {
        if (expected.clipboardSettings != actual.clipboardSettings) return false
        val expectedPinned = expected.clipboardPinned.orEmpty()
        val actualTexts =
            actual.clipboardPinned
                .orEmpty()
                .filter { it.kind == ClipKind.TEXT && it.text.isNotBlank() }
                .map { it.text.trim() }
                .toSet()
        return expectedPinned
            .filter { it.kind == ClipKind.TEXT && it.text.isNotBlank() }
            .all { it.text.trim() in actualTexts }
    }

    private fun ensureBuiltins() = BuiltinBackupDomains.ensure()
}

/** 备份里某域的 Schema 版本字段。新增域只需在注册表登记并在 [Backup] 里加字段。 */
internal fun Backup.schemaVersionOf(domain: BackupDomain): Int = when (domain) {
    BackupDomain.GESTURE -> gestureSchemaVersion
    BackupDomain.TUNE -> tuneSchemaVersion
    BackupDomain.ACTION -> actionSchemaVersion
    BackupDomain.SEARCH -> searchSchemaVersion
    BackupDomain.TODO -> todoSchemaVersion
    BackupDomain.ANNOTATE -> annotateSchemaVersion
    BackupDomain.CLIPBOARD -> clipboardSchemaVersion
    BackupDomain.APP_CONTROL -> appControlSchemaVersion
    BackupDomain.LEDGER -> ledgerSchemaVersion
    BackupDomain.NOTES -> notesSchemaVersion
    BackupDomain.ENTRY -> entrySchemaVersion
}

/** 清空某域的全部内容字段（版本元信息保留不动）。 */
private fun Backup.withoutDomain(domain: BackupDomain): Backup = when (domain) {
    BackupDomain.GESTURE -> copy(
        initialSettings = null,
        gestureSettings = null,
        gestureButtons = null,
        globalGesture = null,
        subGestureSettings = null,
    )

    BackupDomain.TUNE -> copy(advancedSettings = null)

    BackupDomain.ACTION -> copy(actionSettings = null, actionLibrarySettings = null)

    BackupDomain.SEARCH -> copy(quickAppLauncherSettings = null, quickSearchSettings = null)

    BackupDomain.TODO -> copy(todoConfig = null)

    BackupDomain.ANNOTATE -> copy(annotateSettings = null)

    BackupDomain.CLIPBOARD -> copy(clipboardSettings = null, clipboardPinned = null)

    BackupDomain.APP_CONTROL -> copy(appControlSettings = null)

    BackupDomain.LEDGER -> copy(ledgerConfig = null)

    BackupDomain.NOTES -> copy(notesConfig = null)

    BackupDomain.ENTRY -> copy(entryConfig = null)
}

/** 去掉版本元信息，只留各域内容；用于恢复后的内容比对。 */
private fun Backup.withoutVersionMetadata(): Backup = copy(
    backupFormatVersion = 0,
    gestureSchemaVersion = 0,
    tuneSchemaVersion = 0,
    actionSchemaVersion = 0,
    searchSchemaVersion = 0,
    todoSchemaVersion = 0,
    annotateSchemaVersion = 0,
    clipboardSchemaVersion = 0,
    appControlSchemaVersion = 0,
    ledgerSchemaVersion = 0,
    notesSchemaVersion = 0,
    entrySchemaVersion = 0,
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
        register(domain = BackupDomain.GESTURE, schemaVersion = BackupVersions.GESTURE) {
            it.initialSettings == null &&
                it.gestureSettings == null &&
                it.gestureButtons == null &&
                it.globalGesture == null &&
                it.subGestureSettings == null
        }
        register(domain = BackupDomain.TUNE, schemaVersion = BackupVersions.TUNE) {
            it.advancedSettings == null
        }
        register(domain = BackupDomain.ACTION, schemaVersion = BackupVersions.ACTION) {
            it.actionSettings == null && it.actionLibrarySettings == null
        }
        register(domain = BackupDomain.SEARCH, schemaVersion = BackupVersions.SEARCH) {
            it.quickAppLauncherSettings == null && it.quickSearchSettings == null
        }
        register(domain = BackupDomain.TODO, schemaVersion = BackupVersions.TODO) {
            it.todoConfig == null
        }
        register(domain = BackupDomain.ANNOTATE, schemaVersion = BackupVersions.ANNOTATE) {
            it.annotateSettings?.isEmpty() != false
        }
        register(domain = BackupDomain.CLIPBOARD, schemaVersion = BackupVersions.CLIPBOARD) {
            it.clipboardSettings == null && it.clipboardPinned.isNullOrEmpty()
        }
        register(domain = BackupDomain.APP_CONTROL, schemaVersion = BackupVersions.APP_CONTROL) {
            it.appControlSettings?.isEmpty() != false
        }
        register(
            domain = BackupDomain.LEDGER,
            schemaVersion = BackupVersions.LEDGER,
            // 记账域 v2 换成账户体系（支付方式并入账户、条目加账户/转账字段）；旧 v1 备份的
            // `PAYMENT` 枚举与 `paymentMethodId` 读不进来，按 §11.2 丢弃、该域回默认，
            // 不拒整份备份（拒收会连累同机其它域）。
            // 记账条目是用户数据，上限比照趋势域（5–20 条/天，多年 ≈ 数 MB JSON）。
            maxExportBytes = 32L * 1024 * 1024,
        ) { it.ledgerConfig == null }
        register(
            domain = BackupDomain.NOTES,
            schemaVersion = BackupVersions.NOTES,
            // 笔记是用户数据（大量长文），上限比照趋势 / 记账域。
            maxExportBytes = 32L * 1024 * 1024,
        ) { it.notesConfig == null }
        register(
            domain = BackupDomain.ENTRY,
            schemaVersion = BackupVersions.ENTRY,
            // 记录项事件是用户数据（多年打卡 / 随记），上限比照趋势 / 记账 / 笔记域。
            maxExportBytes = 32L * 1024 * 1024,
        ) { it.entryConfig == null }
    }

    private fun register(
        domain: BackupDomain,
        schemaVersion: Int,
        maxExportBytes: Long = DefaultMaxExportBytes,
        isEmpty: (Backup) -> Boolean,
    ) {
        BackupDomainRegistry.register(
            object : BackupDomainSpec {
                override val domain: BackupDomain = domain
                override val schemaVersion: Int = schemaVersion
                override val maxExportBytes: Long = maxExportBytes
                override fun isEmpty(backup: Backup): Boolean = isEmpty(backup)
            },
        )
    }
}

/** 默认单域导出上限，与整机备份保持一致。 */
internal const val DefaultMaxExportBytes = 8L * 1024 * 1024
