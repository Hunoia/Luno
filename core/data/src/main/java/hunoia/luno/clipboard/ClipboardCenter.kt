package hunoia.luno.clipboard

import android.net.Uri
import hunoia.luno.bridge.system.ClipboardContent
import hunoia.luno.bridge.system.ClipboardRead
import hunoia.luno.bridge.system.ImageOutput
import hunoia.luno.bridge.system.SelfWriteGuard
import hunoia.luno.bridge.system.clearTextIfUnchanged
import hunoia.luno.bridge.system.readClipboardRead
import hunoia.luno.bridge.system.writeImageToClipboard
import hunoia.luno.bridge.system.writeTextToClipboard
import hunoia.luno.bridge.ui.assertNotMainThread
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.ClipboardImageDirName
import hunoia.luno.config.model.ClipboardMaxTextChars
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.clearedKeepingPinned
import hunoia.luno.config.model.mergeImported
import hunoia.luno.config.model.remove
import hunoia.luno.config.model.setPinned
import hunoia.luno.config.model.togglePinnedByText
import hunoia.luno.config.model.withMaxEntries
import hunoia.luno.core.AppContext
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.ClipPools
import hunoia.luno.shizuku.ShizukuClipboard
import hunoia.luno.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import hunoia.luno.core.LunoLog as Log

/**
 * 剪贴板的唯一入口（读 / 写 / 捕获 / 历史 / 固定 / 删除）。
 *
 * 业务模块不直接碰 `ClipboardManager` / `ClipData`（`ClipboardSinglePortTest` 守着），
 * 也不各写一套监听：读要 Shizuku 回退、写要打自写标记、记录要按容量与敏感规则入库，
 * 这三件事只在这里发生。
 */
object ClipboardCenter {
    private const val TAG = LOG_TAG

    /**
     * 最近一次被读取/写入/记录的内容键。
     *
     * 捕获监听与页面刷新可能看到同一条主剪贴项（打开面板 → 再打开页面），
     * 只让第一次产生入库/脉冲，避免同内容重复置顶与自动化重复触发。
     */
    private var lastSeenKey: String? = null

    /** 只读历史投影，避免 UI 直连配置存储。 */
    val history: Flow<ClipboardHistory> = ConfigProvider.clipboardHistory

    /** 剪贴板设置（记录开关 / 未固定上限）。 */
    val settings: Flow<ClipboardSettings> = ConfigProvider.clipboardSettings

    /**
     * 搜索池投影：固定文本 + 普通文本历史，均按存储顺序。
     * 搜索面板只消费这一份，不再从裸 `ClipboardHistory` 自己拼。
     */
    val searchTexts: Flow<ClipPools> =
        history.map { it.searchPool() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    /**
     * 最近文本条目（按时间倒序，含固定项）。
     * 空态剪贴卡只消费这一份；[limit] 由调用方按平铺 / 大卡口径传入。
     */
    fun recentTexts(limit: Int): Flow<List<ClipboardEntry>> =
        history.map { it.recentTextEntries(limit) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    // ---------- 读 ----------

    /** 读当前主剪贴项：Shizuku 可用走 shell 桥，否则应用内直读。 */
    suspend fun read(): ClipboardContent? = readDetailed().content

    /**
     * 同 [read]，额外带出自写标记（[ClipboardRead.selfWritten]）。
     *
     * 采集入口 [refresh] 用它判断「这条是 Luno 自己刚写的」，跨进程统一抑制二次入库。
     */
    private suspend fun readDetailed(): ClipboardRead = withContext(Dispatchers.IO) {
        assertNotMainThread("clipboard.read")
        val status = runCatching { ShizukuManager.currentStatus() }.getOrNull()
        if (status?.binderAlive == true && status.permissionGranted) {
            val viaShizuku =
                runCatching { ShizukuClipboard.readRead() }
                    .onFailure { Log.w(TAG, "clipboard read via shizuku failed: ${it.message}") }
                    .getOrNull()
            // 读到内容才算数；Shizuku 返回空（无内容 / 读取失败）时回退应用内直读，与本函数原口径一致。
            if (viaShizuku?.content != null) return@withContext viaShizuku
        }
        runCatching { readClipboardRead(AppContext.get()) }.getOrDefault(ClipboardRead(null, false))
    }

    /**
     * 补一次捕获（页面 / 面板 / 球打开时调用，幂等），并返回读到的内容。
     *
     * 新 ROM 后台不投递剪贴板回调，只能在这些用户可见时机主动读一次；
     * 读到与上次相同的内容不会重复入库。**Luno 自写的内容（`selfWritten`）一律不入库**：
     * 监听宿主在 `:service` 进程，写入在 `:app` 进程，进程内的 [SelfWriteGuard] / [lastSeenKey]
     * 互不可见，只能靠剪贴板自身携带的自写标记跨进程抑制。
     * 需要同时拿“当前项”的调用方（如快捷搜索空态）直接消费返回值，避免先 read 再 refresh 读两次。
     */
    suspend fun refresh(): ClipboardContent? {
        val read = readDetailed()
        val content = read.content ?: return null
        if (shouldRecordCaptured(content, read.selfWritten)) record(content)
        return content
    }

    // ---------- 写 ----------

    /**
     * 唯一写入口：应用直写优先，失败再让 shell 兜底（图片不做 shell 写）。
     * 写入后打自写标记、按规则入库（敏感文本进会话、普通文本/图片进历史）。
     */
    suspend fun write(
        content: ClipboardContent,
        label: String? = null,
        /** 写回历史条目时为 false：内容已在库里，不该再落一份副本 / 再置顶一次。 */
        record: Boolean = true,
    ): Boolean = withContext(Dispatchers.IO) {
        assertNotMainThread("clipboard.write")
        val context = AppContext.get()
        val resolvedLabel = label ?: clipboardLabel()
        val written =
            when (content) {
                is ClipboardContent.Text -> {
                    writeTextToClipboard(AppContext.get(), resolvedLabel, content.text) ||
                        ShizukuClipboard.writeContent(content)
                }

                is ClipboardContent.Image -> {
                    writeImageToClipboard(context, resolvedLabel, content.uri)
                }
            }
        if (written) {
            lastSeenKey = keyOf(content)
            if (record) ingest(content)
        }
        written
    }

    /** 普通文本写回（复制到系统剪贴板并可选记录历史）。 */
    suspend fun copyText(
        text: String,
        label: String? = null,
    ): Boolean {
        if (text.isEmpty()) return false
        return write(ClipboardContent.Text(text), label)
    }

    /**
     * 「复制后自动清除」的唯一入口：只有系统剪贴板仍是 [expected] 时才清空。
     *
     * 读走 [read]（后台直读被拒时自动走 Shizuku），清空同样直清优先、shell 兜底。
     * 中间用户复制了别的内容就什么都不做——误清等于把用户的剪贴板偷走。
     */
    suspend fun clearIfUnchanged(expected: String): Boolean = withContext(Dispatchers.IO) {
        if (expected.isEmpty()) return@withContext false
        val current = read()
        if ((current as? ClipboardContent.Text)?.text != expected) return@withContext false
        if (clearTextIfUnchanged(AppContext.get(), expected)) return@withContext true
        // shell 兜底自己也复核一遍 expected：清空是不可逆操作，宁可不清也不能误清。
        ShizukuClipboard.clearClip(expected)
    }

    /**
     * 同步写文本（无障碍粘贴回退等非 suspend 调用方）。
     *
     * 只做平台写入与自写标记；入库在应用作用域异步完成，不阻塞调用线程。
     */
    fun writeTextImmediate(
        text: String,
        label: String?,
    ): Boolean {
        if (text.isEmpty()) return false
        val content = ClipboardContent.Text(text)
        val ok =
            writeTextToClipboard(AppContext.get(), label ?: clipboardLabel(), text) ||
                ShizukuClipboard.writeContent(content)
        if (ok) {
            lastSeenKey = keyOf(content)
            AppContext.applicationScope?.launch(Dispatchers.IO) { ingest(content) }
        }
        return ok
    }

    /** 图片写回（content URI，聊天/笔记应用可直接粘贴）。 */
    suspend fun copyImage(
        uri: Uri,
        mimeType: String = "image/*",
        label: String? = null,
    ): Boolean = write(ClipboardContent.Image(uri, mimeType), label)

    /**
     * 写回一条历史条目。
     *
     * 图片条目存的是私有目录副本，粘贴方读不到私有文件，所以先落一份图库图再写 URI
     * （与标注导出同口径）；写回本身不再入库，避免每点一次就多一份副本。
     */
    suspend fun copyEntry(entry: ClipboardEntry): Boolean = when (entry.kind) {
        ClipKind.TEXT -> {
            if (entry.text.isBlank()) {
                false
            } else {
                write(ClipboardContent.Text(entry.text), record = false)
            }
        }

        ClipKind.IMAGE -> {
            copyImageFileToClipboard(entry.imagePath, entry.mime)
        }
    }

    /**
     * 把剪贴板目录里的一张本地副本写回系统剪贴板。
     * 悬浮窗 / 面板的「复制图片 / 粘贴图片」共用，避免各处重复「落图库再写剪贴板」。
     */
    suspend fun copyImageFileToClipboard(
        name: String?,
        mime: String?,
    ): Boolean {
        val context = AppContext.get()
        val safeName = name?.takeIf { it.isNotBlank() } ?: return false
        val bitmap =
            withContext(Dispatchers.IO) {
                LocalImageStore.load(context, ClipboardImageDirName, safeName)
            } ?: return false
        return try {
            val uri =
                withContext(Dispatchers.IO) {
                    ImageOutput.saveToGallery(context, bitmap, "clipboard")
                } ?: return false
            // 写回历史条目不再入库：否则每点一次图片就多一份历史副本。
            write(ClipboardContent.Image(uri, mime ?: "image/*"), record = false)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * 分享到 Luno：把外部内容存进剪贴板历史并固定。
     *
     * 这是用户显式动作，不受「记录开关」影响，也不写系统剪贴板（避免劫持用户当前复制内容）；
     * 固定项不参与条数裁剪，语义等同于用户手动固定。图片同样落本地副本。
     */
    suspend fun saveShared(content: ClipboardContent): Boolean = withContext(Dispatchers.IO) {
        val settings = runCatching { ConfigProvider.getClipboardSettings() }.getOrNull()
        val maxEntries = settings?.maxEntries ?: ClipboardSettings().maxEntries
        when (content) {
            is ClipboardContent.Text -> {
                if (content.text.isBlank()) return@withContext false
                if (content.text
                        .trim()
                        .toByteArray(Charsets.UTF_8)
                        .size > ClipboardMaxTextChars
                ) {
                    return@withContext false
                }
                val entry =
                    ClipboardEntry(
                        kind = ClipKind.TEXT,
                        text = content.text,
                        pinned = true,
                        time = System.currentTimeMillis(),
                    )
                val updated =
                    ConfigProvider.recordClipboardEntry(entry, maxEntries)
                        ?: return@withContext false
                pruneImages(updated)
                true
            }

            is ClipboardContent.Image -> {
                val saved =
                    LocalImageStore.saveUri(
                        context = AppContext.get(),
                        dirName = ClipboardImageDirName,
                        uri = content.uri,
                        allowShizuku = false,
                    ) ?: return@withContext false
                val entry =
                    ClipboardEntry(
                        kind = ClipKind.IMAGE,
                        imagePath = saved,
                        mime = content.mimeType,
                        pinned = true,
                        time = System.currentTimeMillis(),
                    )
                val updated =
                    ConfigProvider.recordClipboardEntry(entry, maxEntries)
                        ?: return@withContext false
                pruneImages(updated)
                true
            }
        }
    }

    /** 图片条目的本地副本文件（UI 渲染缩略图用）；文件缺失返回 null。 */
    fun imageFile(name: String?): java.io.File? = name
        ?.takeIf { it.isNotBlank() }
        ?.let { LocalImageStore.file(AppContext.get(), ClipboardImageDirName, it) }

    private fun clipboardLabel(): String = runCatching {
        val context = AppContext.get()
        context.applicationInfo.loadLabel(context.packageManager).toString()
    }.getOrDefault("Luno")

    // ---------- 捕获 ----------

    /** 把读到的内容按规则入库；同内容只记一次。 */
    suspend fun record(content: ClipboardContent?) {
        if (content == null) return
        if (SelfWriteGuard.matches(content)) return
        val key = keyOf(content)
        if (key == lastSeenKey) return
        lastSeenKey = key
        ingest(content)
    }

    private suspend fun ingest(content: ClipboardContent) {
        // 记录开关先于一切分流：关闭后敏感项也不进会话，避免「关了还在记」的错觉。
        val settings = runCatching { ConfigProvider.getClipboardSettings() }.getOrNull()
        if (settings?.recordEnabled == false) return
        when (content) {
            is ClipboardContent.Text -> {
                if (content.text.isBlank()) return
                val entry =
                    ClipboardEntry(
                        kind = ClipKind.TEXT,
                        text = content.text,
                        time = System.currentTimeMillis(),
                    )
                val maxEntries = settings?.maxEntries ?: ClipboardSettings().maxEntries
                ConfigProvider.recordClipboardEntry(entry, maxEntries)?.let { pruneImages(it) }
            }

            is ClipboardContent.Image -> {
                val name =
                    LocalImageStore.saveUri(
                        context = AppContext.get(),
                        dirName = ClipboardImageDirName,
                        uri = content.uri,
                        allowShizuku = true,
                    ) ?: return
                val entry =
                    ClipboardEntry(
                        kind = ClipKind.IMAGE,
                        imagePath = name,
                        mime = content.mimeType,
                        time = System.currentTimeMillis(),
                    )
                val maxEntries = settings?.maxEntries ?: ClipboardSettings().maxEntries
                ConfigProvider.recordClipboardEntry(entry, maxEntries)?.let { pruneImages(it) }
            }
        }
    }

    // ---------- 历史操作 ----------

    /** 固定 / 取消固定；固定会置顶（固定后立刻可见）。 */
    suspend fun setPinned(
        id: String,
        pinned: Boolean,
    ) {
        ConfigProvider.updateClipboardHistory { it.setPinned(id, pinned) }
    }

    suspend fun pin(id: String) = setPinned(id, true)

    suspend fun unpin(id: String) = setPinned(id, false)

    /**
     * 按文本切换固定态：搜索面板只传文本，不再自己遍历 `ClipboardHistory` 找 id。
     * 同文本以 trim 后全等匹配（与记录去重口径一致）；读改写一次原子完成。
     */
    suspend fun togglePinnedText(text: String) {
        ConfigProvider.updateClipboardHistory { it.togglePinnedByText(text) }
    }

    /**
     * 手动添加一条文本记录：默认固定、不受「记录剪贴板」开关影响（显式动作优先于自动捕获）。
     *
     * 空白 / 超长（[ClipboardMaxTextChars]）直接拒绝；同内容命中时走 [ClipboardHistory.record]
     * 的去重口径，`pinned` 只升不降——已存在的普通条目也会升级为固定并置顶。
     * 只写入历史，不改系统剪贴板。
     */
    suspend fun addPinnedText(text: String): Boolean {
        if (text.isBlank()) return false
        if (text.trim().toByteArray(Charsets.UTF_8).size > ClipboardMaxTextChars) return false
        val settings = runCatching { ConfigProvider.getClipboardSettings() }.getOrNull()
        val maxEntries = settings?.maxEntries ?: ClipboardSettings().maxEntries
        val entry =
            ClipboardEntry(
                kind = ClipKind.TEXT,
                text = text,
                pinned = true,
                time = System.currentTimeMillis(),
            )
        val updated = ConfigProvider.recordClipboardEntry(entry, maxEntries) ?: return false
        pruneImages(updated)
        return true
    }

    suspend fun remove(id: String) {
        val history = ConfigProvider.updateClipboardHistory { it.remove(id) } ?: return
        pruneImages(history)
    }

    /** 清空全部未固定项（两种类型）、保留固定项（部件「清空」口径）。 */
    suspend fun clear() {
        val history = ConfigProvider.updateClipboardHistory { it.clearedKeepingPinned() } ?: return
        pruneImages(history)
    }

    /** 清空某内容类型的未固定项：保留该类型固定项与其它类型（与页面「清空本页」口径一致）。 */
    suspend fun clear(kind: ClipKind) {
        val history = ConfigProvider.updateClipboardHistory { it.clearedKeepingPinned(kind) } ?: return
        pruneImages(history)
    }

    /**
     * JSON 导入：按 trim 去重合并，保留导入项的固定标记；返回导入后的总条数。
     *
     * 规则在 `ClipboardHistory.mergeImported`（纯函数，可单测），这里只负责读设置、
     * 落盘与清理被裁剪掉的图片副本。
     */
    suspend fun mergeImported(imported: List<hunoia.luno.config.model.ClipboardExportEntry>): Int {
        if (imported.isEmpty()) return history.first().entries.size
        val settings = runCatching { ConfigProvider.getClipboardSettings() }.getOrNull()
        val maxEntries = settings?.maxEntries ?: ClipboardSettings().maxEntries
        val updated =
            ConfigProvider.updateClipboardHistory {
                it.mergeImported(imported, System.currentTimeMillis(), maxEntries)
            } ?: return history.first().entries.size
        pruneImages(updated)
        return updated.entries.size
    }

    // ---------- 设置 ----------

    suspend fun updateSettings(transform: suspend (ClipboardSettings) -> ClipboardSettings) {
        ConfigProvider.updateClipboardSettings(transform)
        val max = ConfigProvider.getClipboardSettings().maxEntries
        ConfigProvider.updateClipboardHistory { it.withMaxEntries(max) }?.let { pruneImages(it) }
    }

    /** 启动 / 写入后清理没有条目引用的图片副本（条目删除、裁剪、清空、崩溃残留）。 */
    suspend fun pruneImages() {
        val current = runCatching { history.first() }.getOrNull() ?: return
        pruneImages(current)
    }

    private fun pruneImages(history: ClipboardHistory) {
        val keep = history.entries.mapNotNull { it.imagePath }.toSet()
        runCatching { LocalImageStore.prune(AppContext.get(), ClipboardImageDirName, keep) }
    }

    private fun keyOf(content: ClipboardContent): String = when (content) {
        is ClipboardContent.Text -> "t:${content.text.trim()}"
        is ClipboardContent.Image -> "i:${content.uri}"
    }

    /** 启动时清理孤儿图片文件；由进程入口调用一次即可。 */
    suspend fun onProcessStart() {
        pruneImages()
    }
}

/**
 * 采集是否入库的唯一判据（**纯函数**，JVM 单测覆盖，不触碰 Android / 单例）：
 * 空内容不入库；**Luno 自写（`selfWritten`）内容不入库** —— 否则监听宿主进程
 * 会把自己刚写进剪贴板的图片 / 文本再记一份，表现为「复制一张图，列表多出一张同样的图」。
 */
internal fun shouldRecordCaptured(
    content: ClipboardContent?,
    selfWritten: Boolean,
): Boolean = content != null && !selfWritten
