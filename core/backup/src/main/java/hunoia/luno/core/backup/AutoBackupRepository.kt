package hunoia.luno.core.backup

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import hunoia.luno.core.LOG_TAG
import java.io.File
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import hunoia.luno.core.LunoLog as Log

/**
 * 定时自动备份的 SAF 落盘：在用户选定目录下建一个**受管子目录**，把整机备份写进去，
 * 并按修改时间滚动清理。
 *
 * 为什么用子目录：文件名支持用户自定义模板（完全自由），无法再靠文件名前缀识别"这是我们的
 * 文件"。把备份集中到受管子目录 `LunoBackup/` 后，只管理该目录内的 `*.zip` 即可，既支持自由
 * 命名，也绝不会误删用户放在同一父目录里的其它文件。
 *
 * 老版本把 `luno-backup-*.zip` 直接写在所选目录根部：[listBackups] 仍会**只读**列出它们
 * （可恢复），但清理只发生在受管子目录内，绝不会自动删这些老文件。
 */
object AutoBackupRepository {
    /** 受管子目录名（所选目录 / LunoBackup / *.zip）。 */
    const val SUBFOLDER = "LunoBackup"

    /** 旧版自动备份文件名前缀（仅用于识别根部历史文件，只读列出，不清理）。 */
    const val FILE_PREFIX = "luno-backup-"

    const val ZIP_MIME = "application/zip"

    /** 目录里保留的自动备份份数（含最新一份）。 */
    const val KEEP = 7

    /** 备份失败的稳定原因码：存进 `AutoBackupSettings.lastError`，由 UI 映射成文案。 */
    enum class Failure {
        /** 持久化目录授权被系统/ROM 回收，或目录已被删除。 */
        PERMISSION_LOST,

        /** 目录树里建不出文档（无写权限 / 目录被删 / provider 异常）。 */
        CREATE_FAILED,

        /** 写入过程失败（读配置、打包、写流任一环节）。 */
        WRITE_FAILED,

        /** 备份超过 8MB 上限，被 `BackupOperator` 拒绝。 */
        TOO_LARGE,

        /**
         * SAF 在该 ROM 上无法创建文档，兜底直写需要「所有文件访问」，
         * 但用户还没授予（`Environment.isExternalStorageManager()` 为 false）。
         */
        NEED_ALL_FILES,

        /** 兜底直写只支持内部存储（primary 卷）；用户在外部存储/SD 卡上选的目录。 */
        UNSUPPORTED_LOCATION,

        /** 其余未分类异常。 */
        UNKNOWN,
    }

    class AutoBackupException(
        val failure: Failure,
        cause: Throwable? = null,
    ) : Exception("auto backup failed: $failure", cause)

    /** `luno-backup-<yyyyMMdd>-<HHmmss>[-序号].zip` 这类旧命名的历史文件；只读列出用。 */
    internal fun isLegacyAutoBackupName(name: String): Boolean {
        if (!name.startsWith(FILE_PREFIX) || !name.endsWith(".zip")) return false
        val stamp = name.removePrefix(FILE_PREFIX).removeSuffix(".zip")
        val parts = stamp.split("-")
        if (parts.size != 2 && parts.size != 3) return false
        val (date, time) = parts
        if (date.length != 8 || time.length != 6) return false
        if (!date.all { it.isDigit() } || !time.all { it.isDigit() }) return false
        if (parts.size == 3) {
            val sequence = parts[2]
            if (sequence.isEmpty() || !sequence.all { it.isDigit() }) return false
        }
        return true
    }

    /** 按模板生成一个（尚未去重的）文件名，含 `.zip`。 */
    fun newDisplayName(
        template: String,
        appName: String,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = BackupFileNameTemplate.render(template, appName, nowMs, zone)

    /**
     * 同名不覆盖：时钟回拨 / 同秒重试会撞名，追加 `-1`、`-2`…直到不撞。
     * 返回的是完整文件名（含扩展名）。
     */
    fun uniqueName(
        base: String,
        existing: Collection<String>,
    ): String {
        if (base !in existing) return base
        val dot = base.lastIndexOf('.')
        val stem = base.substring(0, dot)
        val suffix = base.substring(dot)
        for (i in 1..999) {
            val candidate = "$stem-$i$suffix"
            if (candidate !in existing) return candidate
        }
        // 撞满 1000 次：正常用不到，兜底不返回已存在的名字。
        return "$stem-${System.currentTimeMillis()}$suffix"
    }

    /** 目录里的一份文件（名 + 修改时间），清理排序用。 */
    data class BackupEntry(
        val name: String,
        val lastModifiedMs: Long,
    )

    /**
     * 需要删除的文件名（受管子目录里超出 [keep] 的最旧若干份）。
     *
     * 按修改时间倒序（拿不到 mtime 时按名字倒序兜底），只认 `.zip`。受管子目录里的文件
     * 都是我们写的，不存在"误删用户文件"的问题。
     */
    fun selectPrunable(
        entries: Collection<BackupEntry>,
        keep: Int = KEEP,
    ): List<String> = entries
        .filter { it.name.endsWith(".zip", ignoreCase = true) }
        .sortedWith(
            compareByDescending<BackupEntry> { it.lastModifiedMs }
                .thenByDescending { it.name },
        )
        .drop(keep.coerceAtLeast(0))
        .map { it.name }

    /** 持久化授权是否还持有该 tree（系统可能在存储清理时回收）。 */
    fun hasPersistedTree(
        context: Context,
        treeUri: Uri,
    ): Boolean = context.contentResolver.persistedUriPermissions.any {
        it.uri == treeUri && it.isReadPermission && it.isWritePermission
    }

    /**
     * 目录的显示名（`Luno`、`SD 卡/backup` …），用于子页展示。
     * 拿不到（授权已失效 / provider 不给）返回 null，调用方退回原始 uri 或「未选择」。
     */
    fun treeDisplayName(
        context: Context,
        treeUri: Uri,
    ): String? {
        if (treeUri.authority == null) return null
        val docUri = rootDocumentUri(treeUri)
        return runCatching {
            context.contentResolver
                .query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    /**
     * 目录里的自动备份列表（新 → 旧）。
     *
     * 优先列受管子目录里的文件；再补上根部旧命名（`luno-backup-*.zip`）的历史文件（只读，
     * [AutoBackupFile.isLegacy] = true）。用于子页「从自动备份恢复」。
     */
    fun listBackups(
        context: Context,
        treeUri: Uri,
    ): List<AutoBackupFile> {
        if (treeUri.authority == null) return emptyList()
        val result = mutableListOf<AutoBackupFile>()
        val subDocId = findSubfolderDocId(context, treeUri)
        if (subDocId != null) {
            childDocs(context, treeUri, subDocId)
                .filter { it.isFile && it.name.endsWith(".zip", ignoreCase = true) }
                .forEach {
                    result += AutoBackupFile(it.name, it.documentUri(treeUri), it.lastModifiedMs, isLegacy = false)
                }
        }
        childDocs(context, treeUri, rootDocumentId(treeUri))
            .filter { it.isFile && isLegacyAutoBackupName(it.name) }
            .forEach {
                result += AutoBackupFile(it.name, it.documentUri(treeUri), it.lastModifiedMs, isLegacy = true)
            }
        return result.sortedWith(
            compareByDescending<AutoBackupFile> { it.lastModifiedMs }
                .thenByDescending { it.name },
        )
    }

    /** 目录里全部条目（含用户自己的文件）：撞名判定要看得见别人，不能只看自己产出的。 */
    private data class ChildDoc(
        val docId: String,
        val name: String,
        val lastModifiedMs: Long,
        val isDir: Boolean,
    ) {
        /**
         * tree 授权覆盖的 document URI：必须用 `buildDocumentUriUsingTree` 从 tree 派生。
         * 裸 `buildDocumentUri` 不在 tree 授权范围内，openInputStream 会被
         * `FileSystemProvider.checkFileOpenPermission` 拒为 SecurityException（MANAGE_DOCUMENTS）。
         */
        fun documentUri(treeUri: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

        val isFile: Boolean get() = !isDir
    }

    private fun rootDocumentId(treeUri: Uri): String = DocumentsContract.getTreeDocumentId(treeUri)

    private fun rootDocumentUri(treeUri: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId(treeUri))

    private fun childDocs(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
    ): List<ChildDoc> {
        // 子树查询必须用 tree 形式（标准 API）；该形式在本 ROM 上已验证可查询。
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val result = mutableListOf<ChildDoc>()
        context.contentResolver
            .query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val modified = if (cursor.isNull(2)) 0L else cursor.getLong(2)
                    val mime = if (cursor.isNull(3)) "" else cursor.getString(3)
                    result += ChildDoc(docId, name, modified, isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR)
                }
            }
        return result
    }

    /** 受管子目录的 docId；不存在返回 null（不创建）。 */
    private fun findSubfolderDocId(
        context: Context,
        treeUri: Uri,
    ): String? = childDocs(context, treeUri, rootDocumentId(treeUri))
        .firstOrNull { it.isDir && it.name == SUBFOLDER }
        ?.docId

    /** 找到或创建受管子目录，返回其 docId；provider 不支持时返回 null（走直写兜底）。 */
    private fun findOrCreateSubfolder(
        context: Context,
        treeUri: Uri,
    ): String? {
        findSubfolderDocId(context, treeUri)?.let { return it }
        val parentDocId = rootDocumentId(treeUri)
        val created = createDocument(context, treeUri, parentDocId, DocumentsContract.Document.MIME_TYPE_DIR, SUBFOLDER)
        return created?.let { runCatching { DocumentsContract.getDocumentId(it) }.getOrNull() }
    }

    /**
     * 在 [treeUri] 目录里新建一份整机备份（写入受管子目录），返回写入的文件名。
     *
     * 写完立即按保留策略清理旧份；清理失败只记日志，不影响「这次备份成功」的结论。
     * SAF 建目录 / 建文档失败时（个别 ROM 的 provider 无法通过授权创建）走**直写兜底**：
     * 把 tree 解析成真实路径直接写文件（仅 primary 卷、需「所有文件访问」）。
     */
    suspend fun writeBackup(
        context: Context,
        treeUri: Uri,
        keep: Int = KEEP,
        template: String,
        appName: String,
    ): String {
        if (!hasPersistedTree(context, treeUri)) {
            throw AutoBackupException(Failure.PERMISSION_LOST)
        }
        val nowMs = System.currentTimeMillis()
        val subDocId = runCatching { findOrCreateSubfolder(context, treeUri) }.getOrNull()
        if (subDocId != null) {
            val existing =
                runCatching { childDocs(context, treeUri, subDocId).map { it.name } }
                    .getOrElse { emptyList() }
            val name = uniqueName(newDisplayName(template, appName, nowMs), existing)
            val safDoc = createDocument(context, treeUri, subDocId, ZIP_MIME, name)
            if (safDoc != null) {
                try {
                    BackupOperator.backup(context, safDoc)
                } catch (e: CancellationException) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, safDoc) }
                    throw e
                } catch (e: SecurityException) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, safDoc) }
                    throw AutoBackupException(Failure.PERMISSION_LOST, e)
                } catch (e: BackupOperator.ExportTooLargeException) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, safDoc) }
                    throw AutoBackupException(Failure.TOO_LARGE, e)
                } catch (e: Exception) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, safDoc) }
                    throw AutoBackupException(Failure.WRITE_FAILED, e)
                }
                runCatching { prune(context, treeUri, subDocId, keep, protectName = name) }
                    .onFailure { Log.w(LOG_TAG, "auto backup prune failed: ${it.message}") }
                return name
            }
        }
        return writeDirect(context, treeUri, keep, template, appName, nowMs)
    }

    /** 直写兜底：SAF 建目录 / 建文档不可用时的文件系统写入 + 文件级清理。 */
    private suspend fun writeDirect(
        context: Context,
        treeUri: Uri,
        keep: Int,
        template: String,
        appName: String,
        nowMs: Long,
    ): String {
        val dir =
            resolvePrimaryDir(treeUri)?.let { File(it, SUBFOLDER) }
                ?: throw AutoBackupException(Failure.UNSUPPORTED_LOCATION)
        if (!Environment.isExternalStorageManager()) {
            throw AutoBackupException(Failure.NEED_ALL_FILES)
        }
        dir.mkdirs()
        val existing = dir.list()?.toList().orEmpty()
        val name = uniqueName(newDisplayName(template, appName, nowMs), existing)
        val target = File(dir, name)
        try {
            BackupOperator.backupToFile(context, target)
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (e: SecurityException) {
            throw AutoBackupException(Failure.PERMISSION_LOST, e)
        } catch (e: BackupOperator.ExportTooLargeException) {
            target.delete()
            throw AutoBackupException(Failure.TOO_LARGE, e)
        } catch (e: Exception) {
            target.delete()
            throw AutoBackupException(Failure.WRITE_FAILED, e)
        }
        pruneDirect(dir, keep, protectName = name)
        return name
    }

    /**
     * tree 文档 id（`primary:Hunoia/lunobackup`）→ 真实目录。
     * 只支持 primary 卷（内部存储）；外部存储 / SD 卡没有可靠的可写路径映射，返回 null。
     */
    @Suppress("DEPRECATION")
    private fun resolvePrimaryDir(treeUri: Uri): File? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val colon = docId.indexOf(':')
        if (colon < 0) return null
        val volume = docId.substring(0, colon)
        val relative = docId.substring(colon + 1)
        if (volume != "primary" || relative.isBlank()) return null
        return File(Environment.getExternalStorageDirectory(), relative)
    }

    /** 文件级保留清理（直写路径）；只删受管子目录内的旧 zip，永不删刚写好的那份。 */
    private fun pruneDirect(
        dir: File,
        keep: Int,
        protectName: String,
    ) {
        val files = dir.listFiles().orEmpty().filter { it.isFile }
        val byName = files.associateBy { it.name }
        val entries = files.map { BackupEntry(it.name, it.lastModified()) }
        for (name in selectPrunable(entries, keep)) {
            if (name == protectName) continue
            runCatching { byName[name]?.delete() }
                .onFailure { Log.w(LOG_TAG, "auto backup delete $name failed: ${it.message}") }
        }
    }

    /**
     * 新建文档（文件或目录），返回可用的 URI。
     *
     * 先走标准形式（framework API，parent 走 call uri + extras）。部分 ROM 的
     * `DocumentsProvider.callUnchecked` 会做 `enforceTreeForExtraUris`，其中 `enforceTree`
     * 用 `getDocumentId` 校验 extras 里的 parent URI——tree URI 会被判为「Invalid URI」，
     * 裸 document URI 又不在 tree 授权内（SecurityException：MANAGE_DOCUMENTS）。
     * 这类 ROM 上改用**手动组装 call**：extras 只放 mime / displayName（**不放 parent**），
     * parent 继续由 call uri 携带——与 AOSP 语义等价，正常设备同样成立。
     * 返回的仍是可直接 `openOutputStream` 的 document URI（tree 授权覆盖其下 document URI）。
     */
    private fun createDocument(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        mime: String,
        name: String,
    ): Uri? {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val standard =
            runCatching {
                DocumentsContract.createDocument(resolver, parent, mime, name)
            }.getOrElse { e ->
                Log.w(LOG_TAG, "createDocument(tree) failed: ${e::class.simpleName}: ${e.message}")
                null
            }
        if (standard != null) return standard

        val extras =
            Bundle().apply {
                // 常量在 framework 里是 hidden，字面量与 AOSP 一致：
                // DocumentsContract.EXTRA_MIME_TYPE / EXTRA_DISPLAY_NAME / EXTRA_PARENT_URI /
                // METHOD_CREATE_DOCUMENT。parent 必须给（call 语义要求），且得是 tree 派生的
                // document URI——裸 document URI 过不了 enforceTree 校验。
                putString("android.provider.extra.MIME_TYPE", mime)
                putString("android.provider.extra.DISPLAY_NAME", name)
                putParcelable("android.provider.extra.PARENT_URI", parent)
            }
        val out =
            runCatching {
                resolver.call(treeUri, "android.content.createDocument", null, extras)
            }.getOrElse { e ->
                Log.w(LOG_TAG, "createDocument(manual call) failed: ${e::class.simpleName}: ${e.message}")
                null
            } ?: return null
        val created = out.getParcelable("android.provider.extra.URI", Uri::class.java)
        if (created == null) Log.w(LOG_TAG, "createDocument(manual call) returned no EXTRA_URI: $out")
        return created
    }

    /** 只删受管子目录里超出保留份数的旧备份，永不删刚写好的那份。 */
    private fun prune(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        keep: Int,
        protectName: String,
    ) {
        val docs = childDocs(context, treeUri, parentDocId)
        val byName = docs.associateBy { it.name }
        val entries = docs.filter { it.isFile }.map { BackupEntry(it.name, it.lastModifiedMs) }
        for (name in selectPrunable(entries, keep)) {
            if (name == protectName) continue
            val doc = byName[name] ?: continue
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, doc.documentUri(treeUri)) }
                .onFailure { Log.w(LOG_TAG, "auto backup delete $name failed: ${it.message}") }
        }
    }
}

/** 目录里的一份自动备份。 */
data class AutoBackupFile(
    /** 文件名（受管子目录里的自由命名 zip，或根部旧 `luno-backup-*.zip`）。 */
    val name: String,
    /** tree 派生的 document URI（`content://…/tree/<id>/document/<docId>`）：可直接交给 precheck / restore。 */
    val uri: Uri,
    /** provider 报告的最后修改时刻（epoch ms）；拿不到为 0。 */
    val lastModifiedMs: Long,
    /** 是否为旧版写在目录根部、仅只读列出的历史备份。 */
    val isLegacy: Boolean = false,
)
