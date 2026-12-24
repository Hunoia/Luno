package hunoia.luno.core.backup

import android.content.Context
import android.net.Uri
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.Paths
import hunoia.luno.core.domain.JsonSerializer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupOperator {
    private const val ZIP_BACKUP = "backup"
    private const val ZIP_ICONS = "icons"

    /**
     * 手动备份 / 单域导出与定时自动备份共用 [backupDir] 下的固定临时文件名，
     * 同时跑会互踩（zip 写到一半被另一个调用 `deleteRecursively`）。
     * `restore` / `importDomain` 也共用固定的 `restoreDir`，所以同样纳入这把进程内互斥锁。
     */
    private val operationMutex = Mutex()

    /** 导出超过 8MB 上限。自动备份据此映射成「备份过大」，而不是笼统的写入失败。 */
    class ExportTooLargeException(
        val bytes: Long,
    ) : IllegalStateException("backup failed: exceeds 8MB ($bytes bytes)")

    /**
     * 单个 zip entry 解压后的字节上限。
     *
     * zip entry 的 size 字段可以伪造，所以不能信任 `entry.size`；必须边读边计数。
     * 备份文件来自用户选中的 URI，恶意构造的 zip bomb 会让无上限的 readBytes/copyTo 直接 OOM。
     */
    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024

    /**
     * 导出文件整体上限（整机/单域统一）：8MB，超限拒绝并提示。
     * 与 [MAX_ENTRY_BYTES] 分工不同：后者防 zip bomb，前者防正常备份无限膨胀。
     */
    private const val MAX_EXPORT_BYTES = 8L * 1024 * 1024

    /** 导入时外层压缩包上限（防 zip bomb / 误选大文件占满缓存）。 */
    private const val MAX_IMPORT_BYTES = 64L * 1024 * 1024

    private class EntryTooLargeException(
        val entryName: String,
    ) : Exception("zip entry too large: $entryName")

    /** 边读边计数地拷贝，超过上限立即中止（不信任任何声明大小）。 */
    private fun java.io.InputStream.copyToLimited(
        out: java.io.OutputStream,
        limit: Long,
        label: String,
    ) {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw EntryTooLargeException(label)
            out.write(buf, 0, n)
        }
    }

    /** 有上限地读完一个 entry；超过 [MAX_ENTRY_BYTES] 立即抛 [EntryTooLargeException] */
    private fun ZipInputStream.readEntryLimited(name: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY_BYTES) throw EntryTooLargeException(name)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** 有上限地把一个 entry 流到文件；超过 [MAX_ENTRY_BYTES] 立即中止并删除半成品 */
    private fun ZipInputStream.copyEntryLimited(
        name: String,
        out: FileOutputStream,
    ) {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        try {
            while (true) {
                val n = read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_ENTRY_BYTES) throw EntryTooLargeException(name)
                out.write(buf, 0, n)
            }
        } catch (e: EntryTooLargeException) {
            runCatching { out.close() }
            throw e
        }
    }

    private val backupDir get() = "${Paths.AppCache}/backup"
    private val restoreDir get() = "${Paths.AppCache}/restore"

    private val backupItemFilePath get() = "$backupDir/$ZIP_BACKUP"
    private val zipIconPath get() = "$backupDir/$ZIP_ICONS"
    private val zipFilePath get() = "$backupDir/zip"
    private val restoreFilePath get() = "$restoreDir/restore"

    /** 把一个目录下的平铺文件打成 zip（空目录也生成合法空 zip）。 */
    private fun zipDirectory(
        sourceDir: String,
        target: File,
    ) {
        target.delete()
        target.createNewFile()
        val files = File(sourceDir).listFiles()?.filter { it.isFile } ?: emptyList()
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            for (file in files) {
                zos.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    suspend fun backup(
        context: Context,
        saveTo: Uri,
    ) = operationMutex.withLock {
        try {
            val zipFile = buildBackupZip()
            val outputStream =
                context.contentResolver.openOutputStream(saveTo)
                    ?: throw IllegalStateException("Failed to open output stream for backup")
            outputStream.use { os ->
                zipFile.inputStream().use { it.copyTo(os) }
                os.flush()
            }
        } finally {
            File(backupDir).deleteRecursively()
        }
    }

    /**
     * 直写备份：SAF 在个别 ROM 上无法创建文档（见 `AutoBackupRepository.createBackupDocument`），
     * 兜底把整机备份 zip 写到真实文件路径（需「所有文件访问」授权，仅 primary 卷）。
     */
    suspend fun backupToFile(
        context: Context,
        target: File,
    ) = operationMutex.withLock {
        try {
            val zipFile = buildBackupZip()
            target.outputStream().use { os ->
                zipFile.inputStream().use { it.copyTo(os) }
                os.flush()
            }
        } finally {
            File(backupDir).deleteRecursively()
        }
    }

    /** 在 [backupDir] 构建整机备份 zip（含 icons），返回 zip 文件；超 8MB 抛 [ExportTooLargeException]。 */
    private suspend fun buildBackupZip(): File {
        File(backupDir).mkdirs()

        val backupItemBytes = getBackupItemBytes()
        val backupItemFile =
            File(backupItemFilePath).also {
                it.delete()
                it.createNewFile()
                it.appendBytes(backupItemBytes)
            }

        // 真正需要备份的用户数据是 shortcut_icons —— 快捷方式位图图标。
        val zipIconDirFile = File(zipIconPath)
        zipDirectory(Paths.ShortcutIcons, zipIconDirFile)

        val zipFile =
            File(zipFilePath).also {
                it.delete()
                it.createNewFile()
            }
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            for (file in listOf(backupItemFile, zipIconDirFile)) {
                zos.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        if (zipFile.length() > MAX_EXPORT_BYTES) {
            throw ExportTooLargeException(zipFile.length())
        }
        return zipFile
    }

    fun precheckRestore(
        context: Context,
        restoreFrom: Uri,
    ): RestorePrecheckResult {
        val restoreDirFile = File(restoreDir).also { it.mkdirs() }
        val tempFile =
            File(restoreDirFile, "$ZIP_BACKUP.precheck").also {
                it.delete()
                it.createNewFile()
            }
        try {
            val inputStream =
                runCatching { context.contentResolver.openInputStream(restoreFrom) }
                    .getOrNull() ?: return RestorePrecheckResult.Failed(RestorePrecheckFailure.CannotReadFile)
            try {
                inputStream.use { stream ->
                    tempFile.outputStream().use { out -> stream.copyToLimited(out, MAX_IMPORT_BYTES, "import") }
                }
            } catch (_: Exception) {
                return RestorePrecheckResult.Failed(RestorePrecheckFailure.CannotReadFile)
            }
            return precheckRestoreFile(tempFile)
        } finally {
            tempFile.delete()
        }
    }

    fun precheckRestoreFile(zipFile: File): RestorePrecheckResult {
        if (!zipFile.isFile || zipFile.length() == 0L) {
            return RestorePrecheckResult.Failed(RestorePrecheckFailure.CannotReadFile)
        }
        val backupBytes =
            runCatching { scanZipEntries(zipFile) }
                .getOrElse { e ->
                    // zip bomb 会在这里被 MAX_ENTRY_BYTES 挡下；记一笔具体原因便于排查
                    hunoia.luno.core.LunoLog
                        .w(LOG_TAG, "precheckRestore: ${e::class.simpleName}: ${e.message}")
                    return RestorePrecheckResult.Failed(RestorePrecheckFailure.InvalidFormat)
                }
        if (backupBytes == null) {
            return RestorePrecheckResult.Failed(RestorePrecheckFailure.InvalidFormat)
        }
        val decoded =
            BackupCodec.decode(backupBytes)
                ?: return RestorePrecheckResult.Failed(RestorePrecheckFailure.VerificationFailed)
        val backup = decoded.backup
        if (backup.isEmpty()) {
            return RestorePrecheckResult.Failed(
                // 有内容却全段读不回来：不是「空备份」，是数据坏了。
                if (decoded.unreadableDomains.isEmpty()) {
                    RestorePrecheckFailure.EmptyBackup
                } else {
                    RestorePrecheckFailure.VerificationFailed
                },
            )
        }
        // 新版本备份导入旧版 app：只拒「一个域都恢复不了」，不再整份拒绝——
        // 部分域来自更新版本时按域跳过，由恢复结果告知用户。
        val plan = BackupDomainRegistry.plan(backup, decoded.unreadableDomains)
        if (plan.isEmpty) {
            val allTooNew = plan.skipped.all { it.reason == RestoreSkipReason.VersionTooNew }
            return RestorePrecheckResult.Failed(
                if (allTooNew) RestorePrecheckFailure.UnsupportedVersion else RestorePrecheckFailure.VerificationFailed,
            )
        }
        return RestorePrecheckResult.Passed
    }

    /**
     * 读取并解析备份，返回可供「恢复时选域」的域清单（含每域是否可恢复）。
     *
     * 与 [precheckRestore] 的区别：这里不只回答"能不能恢复"，还把**备份里实际包含哪些域**
     * 摊开给 UI，让用户在恢复前勾选。失败时 [RestoreInspection.failure] 给出原因。
     */
    fun inspect(
        context: Context,
        restoreFrom: Uri,
    ): RestoreInspection {
        val restoreDirFile = File(restoreDir).also { it.mkdirs() }
        val tempFile =
            File(restoreDirFile, "$ZIP_BACKUP.inspect").also {
                it.delete()
                it.createNewFile()
            }
        try {
            val inputStream =
                runCatching { context.contentResolver.openInputStream(restoreFrom) }
                    .getOrNull() ?: return RestoreInspection(failure = RestorePrecheckFailure.CannotReadFile)
            try {
                inputStream.use { stream ->
                    tempFile.outputStream().use { out -> stream.copyToLimited(out, MAX_IMPORT_BYTES, "import") }
                }
            } catch (_: Exception) {
                return RestoreInspection(failure = RestorePrecheckFailure.CannotReadFile)
            }
            return inspectFile(tempFile)
        } finally {
            tempFile.delete()
        }
    }

    private fun inspectFile(zipFile: File): RestoreInspection {
        if (!zipFile.isFile || zipFile.length() == 0L) {
            return RestoreInspection(failure = RestorePrecheckFailure.CannotReadFile)
        }
        val backupBytes =
            runCatching { scanZipEntries(zipFile) }
                .getOrElse {
                    hunoia.luno.core.LunoLog
                        .w(LOG_TAG, "inspect: ${it::class.simpleName}: ${it.message}")
                    return RestoreInspection(failure = RestorePrecheckFailure.InvalidFormat)
                }
                ?: return RestoreInspection(failure = RestorePrecheckFailure.InvalidFormat)
        val decoded =
            BackupCodec.decode(backupBytes)
                ?: return RestoreInspection(failure = RestorePrecheckFailure.VerificationFailed)
        return inspectDecoded(decoded)
    }

    internal fun inspectDecoded(decoded: DecodedBackup): RestoreInspection {
        val present =
            BackupDomain.entries.filter { domain ->
                BackupDomainRegistry.contains(domain) &&
                    (
                        !BackupDomainRegistry.spec(domain).isEmpty(decoded.backup) ||
                            domain in decoded.unreadableDomains
                        )
            }
        if (present.isEmpty()) {
            return RestoreInspection(
                failure =
                if (decoded.unreadableDomains.isEmpty()) {
                    RestorePrecheckFailure.EmptyBackup
                } else {
                    RestorePrecheckFailure.VerificationFailed
                },
            )
        }
        val plan = BackupDomainRegistry.plan(decoded.backup, decoded.unreadableDomains)
        val skipByDomain = plan.skipped.associateBy { it.domain }
        val options =
            present.map { domain ->
                val skip = skipByDomain[domain]
                RestoreDomainOption(
                    domain = domain,
                    restorable = skip == null,
                    skipReason = skip?.reason,
                )
            }
        return RestoreInspection(domains = options)
    }

    suspend fun restore(
        context: Context,
        restoreFrom: Uri,
        domains: Set<BackupDomain>? = null,
    ): RestoreOutcome = operationMutex.withLock {
        try {
            val restoreDirFile = File(restoreDir).also { it.mkdirs() }
            val restoreFile =
                File(restoreFilePath).also {
                    it.delete()
                    it.createNewFile()
                }
            val inputStream =
                context.contentResolver.openInputStream(restoreFrom)
                    ?: throw IllegalStateException("Failed to open input stream for restore")
            inputStream.use { stream ->
                restoreFile.outputStream().use { out -> stream.copyToLimited(out, MAX_IMPORT_BYTES, "import") }
            }

            when (val precheck = precheckRestoreFile(restoreFile)) {
                is RestorePrecheckResult.Passed -> {
                    Unit
                }

                is RestorePrecheckResult.Failed -> {
                    throw IllegalStateException("restore failed: precheck ${precheck.reason.name}")
                }
            }

            val extracted = unzipFile(restoreFile, restoreDirFile)
            var outcome: RestoreOutcome? = null
            for (file in extracted) {
                when (file.name) {
                    ZIP_BACKUP -> {
                        outcome =
                            restoreBackupFromBytes(
                                file.readBytes().also {
                                    if (it.size > MAX_ENTRY_BYTES) throw EntryTooLargeException(file.name)
                                },
                                domains,
                            )
                    }

                    ZIP_ICONS -> {
                        restoreShortcutIcons(file, replace = true)
                    }
                }
            }
            return outcome ?: throw IllegalStateException("restore failed: no backup entry found in zip")
        } finally {
            File(restoreDir).deleteRecursively()
        }
    }

    /**
     * 恢复快捷方式图标。全量恢复时整目录替换；单域导入时合并（不动其他域的图标）。
     */
    private fun restoreShortcutIcons(
        iconsZip: File,
        replace: Boolean,
    ) {
        val staging =
            File(iconsZip.parentFile, "$ZIP_ICONS-staging").also {
                it.deleteRecursively()
                it.mkdirs()
            }
        val staged = unzipFile(iconsZip, staging).filter { it.isFile }
        if (staged.isEmpty()) {
            staging.deleteRecursively()
            return
        }
        val target = File(Paths.ShortcutIcons).also { it.mkdirs() }
        if (replace) {
            target.listFiles()?.forEach { it.delete() }
        }
        val stagingRoot = staging.canonicalPath
        staged.forEach { file ->
            val relative = file.canonicalPath.removePrefix(stagingRoot).removePrefix(File.separator)
            if (relative.isEmpty()) return@forEach
            val dest = File(target, relative)
            dest.parentFile?.mkdirs()
            file.copyTo(dest, overwrite = true)
        }
        staging.deleteRecursively()
    }

    /**
     * 单域导出：zip 里只有一个 `backup` 条目（无 images），内容为该域快照。
     * 恢复走 [importDomain]，只写非 null 段。
     */
    suspend fun exportDomain(
        context: Context,
        domain: hunoia.luno.config.model.data.BackupDomain,
        saveTo: Uri,
    ) = operationMutex.withLock {
        val dir = File(backupDir).also { it.mkdirs() }
        try {
            val itemBytes =
                run {
                    val backup = ConfigBackup.snapshotDomain(domain)
                    val json = JsonSerializer.encodeToString(backup)
                    Base64.getEncoder().encode(json.toByteArray())
                }
            val zipFile =
                File(dir, "domain.zip").also {
                    it.delete()
                    it.createNewFile()
                }
            val iconsZip = File(dir, ZIP_ICONS)
            zipDirectory(Paths.ShortcutIcons, iconsZip)
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry(ZIP_BACKUP))
                itemBytes.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
                zos.putNextEntry(ZipEntry(ZIP_ICONS))
                iconsZip.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            if (zipFile.length() > BackupDomainRegistry.maxExportBytes(domain)) {
                throw IllegalStateException(
                    "export failed: domain $domain exceeds ${BackupDomainRegistry.maxExportBytes(domain)} bytes (${zipFile.length()} bytes)",
                )
            }
            val outputStream =
                context.contentResolver.openOutputStream(saveTo)
                    ?: throw IllegalStateException("Failed to open output stream for export")
            outputStream.use { os ->
                zipFile.inputStream().use { it.copyTo(os) }
                os.flush()
            }
        } finally {
            File(backupDir).deleteRecursively()
        }
    }

    /** 单域恢复：只写快照里非 null 的段，其余不动。 */
    suspend fun importDomain(
        context: Context,
        domain: hunoia.luno.config.model.data.BackupDomain,
        restoreFrom: Uri,
    ) = operationMutex.withLock {
        BuiltinBackupDomains.ensure()
        val limit = BackupDomainRegistry.maxExportBytes(domain)
        val restoreDirFile = File(restoreDir).also { it.mkdirs() }
        try {
            val restoreFile =
                File(restoreDirFile, "domain.zip").also {
                    it.delete()
                    it.createNewFile()
                }
            val inputStream =
                context.contentResolver.openInputStream(restoreFrom)
                    ?: throw IllegalStateException("Failed to open input stream for import")
            inputStream.use { stream ->
                restoreFile.outputStream().use { out -> stream.copyToLimited(out, MAX_IMPORT_BYTES, "import") }
            }
            if (restoreFile.length() > limit) {
                throw IllegalStateException("import failed: file exceeds $limit bytes (${restoreFile.length()} bytes)")
            }
            val extracted = unzipFile(restoreFile, restoreDirFile)
            val item =
                extracted.firstOrNull { it.isFile && it.name == ZIP_BACKUP }
                    ?: throw IllegalStateException("import failed: no backup entry found in zip")
            // icons 条目可选（旧域备份没有）：合并导入，不动其他域的图标。
            extracted
                .firstOrNull { it.isFile && it.name == ZIP_ICONS }
                ?.let { restoreShortcutIcons(it, replace = false) }
            val bytes =
                item.readBytes().also {
                    if (it.size > MAX_ENTRY_BYTES) throw EntryTooLargeException(item.name)
                }
            val decoded =
                BackupCodec.decode(bytes)
                    ?: throw IllegalStateException("import failed: backup decode failed")
            val plan = BackupDomainRegistry.plan(decoded.backup, decoded.unreadableDomains)
            // 该域不可恢复（版本更新 / 段读不回来）：抛给调用方，不静默 return。
            val skip = plan.skipped.firstOrNull { it.domain == domain }
            if (skip != null) {
                hunoia.luno.core.LunoLog.w(LOG_TAG, "import skipped domain $domain: ${skip.reason}")
                throw BackupDomainSkippedException(domain, skip.reason)
            }
            val scoped = BackupDomainRegistry.snapshot(plan.allowed, domain)
            if (BackupDomainRegistry.isEmpty(scoped)) {
                throw IllegalStateException("import failed: backup contains no settings for $domain")
            }
            ConfigBackup.restoreDomain(domain, scoped)
        } finally {
            File(restoreDir).deleteRecursively()
        }
    }

    private suspend fun getBackupItemBytes(): ByteArray {
        val backup = ConfigBackup.snapshotAll()
        val json = JsonSerializer.encodeToString(backup)
        return Base64.getEncoder().encode(json.toByteArray())
    }

    private suspend fun restoreBackupFromBytes(
        bytes: ByteArray,
        domains: Set<BackupDomain>? = null,
    ): RestoreOutcome {
        val decoded =
            BackupCodec.decode(bytes)
                ?: throw IllegalStateException("restore failed: backup decode failed")
        if (decoded.backup.isEmpty()) {
            throw IllegalStateException("restore failed: backup contains no settings")
        }
        // 旧备份允许导入；来自更新版本 / 读不回来的域按域跳过，其余域继续恢复。
        val plan = BackupDomainRegistry.plan(decoded.backup, decoded.unreadableDomains)
        if (plan.isEmpty) {
            throw IllegalStateException("restore failed: backup contains no restorable settings")
        }
        // 恢复时可选域：只保留用户勾选的域，其余段置空（恢复语义仍是"缺段保留本机"）。
        val scoped = if (domains == null) plan.allowed else BackupSections.snapshotOf(domains, plan.allowed)
        if (BackupDomainRegistry.isEmpty(scoped)) {
            throw IllegalStateException("restore failed: no restorable settings for selected domains")
        }
        ConfigBackup.restoreAll(scoped)
        val verified = ConfigBackup.snapshotAll()
        // 逐域比较注册表的快照投影：新增备份域时无需再往这里补一条手工字段。
        // 用 scoped 而不是原始 backup：被跳过的 / 未勾选的域本就不写盘，拿它比对必然误报。
        val mismatched =
            BackupDomainRegistry
                .mismatchedAfterRestore(scoped, verified)
                .map { it.name }
        if (mismatched.isNotEmpty()) {
            throw IllegalStateException("restore failed: mismatch after restoreAll: ${mismatched.joinToString()}")
        }
        val skipped = if (domains == null) plan.skipped else plan.skipped.filter { it.domain in domains }
        if (skipped.isNotEmpty()) {
            hunoia.luno.core.LunoLog.w(
                LOG_TAG,
                "restore skipped domains: ${skipped.joinToString { "${it.domain}(${it.reason})" }}",
            )
        }
        return RestoreOutcome(skipped)
    }

    private fun Backup.isEmpty(): Boolean = BackupDomainRegistry.isEmpty(this)

    private fun scanZipEntries(zipFile: File): ByteArray? {
        var backupBytes: ByteArray? = null
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    when (entry.name) {
                        ZIP_BACKUP -> if (backupBytes == null) backupBytes = zis.readEntryLimited(entry.name)
                    }
                }
                entry = zis.nextEntry
            }
        }
        return backupBytes
    }

    private fun unzipFile(
        zipFile: File,
        destDir: File,
    ): List<File> {
        val extracted = mutableListOf<File>()
        val baseDir = destDir.canonicalPath
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val target = File(destDir, entry.name)
                val targetPath = target.canonicalPath
                if (targetPath != baseDir && !targetPath.startsWith(baseDir + File.separator)) {
                    entry = zis.nextEntry
                    continue
                }
                if (!entry.isDirectory) {
                    target.parentFile?.mkdirs()
                    try {
                        FileOutputStream(target).use { fos -> zis.copyEntryLimited(entry.name, fos) }
                    } catch (_: EntryTooLargeException) {
                        target.delete()
                        throw EntryTooLargeException(entry.name)
                    }
                }
                extracted.add(target)
                entry = zis.nextEntry
            }
        }
        return extracted
    }
}
