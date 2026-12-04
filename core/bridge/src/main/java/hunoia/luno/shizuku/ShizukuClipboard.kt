package hunoia.luno.shizuku

import android.content.ClipData
import android.os.IBinder
import hunoia.luno.bridge.system.ClipDescriptionExtras
import hunoia.luno.bridge.system.ClipboardContent
import hunoia.luno.bridge.system.ClipboardRead
import hunoia.luno.bridge.system.SelfWriteGuard
import hunoia.luno.bridge.system.isSelfWritten
import hunoia.luno.bridge.system.toClipboardContent
import hunoia.luno.core.LOG_TAG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method
import hunoia.luno.core.LunoLog as Log

/**
 * 经 Shizuku 以 shell 身份读剪贴板。HyperOS 等新 ROM 对普通应用既不投递
 * OnPrimaryClipChangedListener、也拒绝后台 getPrimaryClip（无障碍不豁免、AppOps 放行无效），
 * 但 shell uid 在放行名单里 —— 实测 shell 侧 `getPrimaryClip(s16 com.android.shell)`
 * 返回真实内容。调用包名必须写 shell 自己的包名：binder 调用由 shizuku_server 以
 * shell uid 发出，写应用包名会被「包不属于调用 uid」校验拒绝。
 *
 * 代理与方法按 binder 存活缓存：Shizuku 重启（服务端换新 binder）后必须重建，
 * 否则缓存里包着死 binder 的代理会让后续每次读取都抛异常，功能静默失效。
 */
object ShizukuClipboard {
    private const val TAG = LOG_TAG
    private const val SHELL_PACKAGE = "com.android.shell"

    /** 一次可用的调用链：代理对象 + 其来源 binder + 选定签名的 getPrimaryClip。 */
    private class Session(
        val proxy: Any,
        val binder: IBinder,
        val method: Method,
        val writeMethod: Method?,
        val clearMethod: Method?,
    )

    @Volatile
    private var session: Session? = null

    private val iclass by lazy { Class.forName("android.content.IClipboard") }

    /**
     * 建一次会话。`getPrimaryClip` 在新旧 ROM 上签名不同（2/3/4 参），且反射返回顺序
     * 不确定 —— 按参数个数从新到旧显式挑，别用 `firstOrNull { name }` 撞运气。
     */
    private fun openSession(): Session {
        val binder =
            checkNotNull(SystemServiceHelper.getSystemService("clipboard")) {
                "clipboard service binder unavailable"
            }
        val stubClass = Class.forName("android.content.IClipboard\$Stub")
        val proxy =
            checkNotNull(
                HiddenApiBypass.invoke(stubClass, null, "asInterface", ShizukuBinderWrapper(binder)),
            ) { "IClipboard.asInterface returned null" }
        val method = pickGetPrimaryClip()
        Log.i(TAG, "shizuku clipboard session ready (${method.parameterCount}-arg signature)")
        return Session(proxy, binder, method, pickSetPrimaryClip(), pickClearPrimaryClip())
    }

    /** `setPrimaryClip` 同样有多个签名（带 attributionTag / userId）；找不到就不支持 shell 写。 */
    private fun pickSetPrimaryClip(): Method? = runCatching {
        HiddenApiBypass
            .getDeclaredMethods(iclass)
            .filterIsInstance<Method>()
            .filter { it.name == "setPrimaryClip" }
            .maxByOrNull { it.parameterCount }
    }.getOrNull()

    /** `clearPrimaryClip` 同样有多个签名；找不到就不支持 shell 清空。 */
    private fun pickClearPrimaryClip(): Method? = runCatching {
        HiddenApiBypass
            .getDeclaredMethods(iclass)
            .filterIsInstance<Method>()
            .filter { it.name == "clearPrimaryClip" }
            .maxByOrNull { it.parameterCount }
    }.getOrNull()

    private fun pickGetPrimaryClip(): Method {
        val candidates =
            HiddenApiBypass
                .getDeclaredMethods(iclass)
                .filterIsInstance<Method>()
                .filter { it.name == "getPrimaryClip" && it.returnType == ClipData::class.java }
        if (candidates.isEmpty()) {
            throw NoSuchMethodException("getPrimaryClip not on $iclass")
        }
        // 新 ROM 在前：4 参（带 deviceId）→ 3 参（带 attributionTag）→ 2 参。
        return candidates.firstOrNull { it.parameterCount == 4 }
            ?: candidates.firstOrNull { it.parameterCount == 3 }
            ?: candidates.firstOrNull { it.parameterCount == 2 }
            ?: throw NoSuchMethodException(
                "unexpected getPrimaryClip signatures: ${candidates.map { it.parameterCount }}",
            )
    }

    private fun currentSession(): Session {
        session?.let { cached ->
            if (cached.binder.isBinderAlive) return cached
            session = null
        }
        synchronized(this) {
            session?.let { cached ->
                if (cached.binder.isBinderAlive) return cached
            }
            return openSession().also { session = it }
        }
    }

    /** 当前剪贴板内容（文本或图片）；无内容/不可用（Shizuku 未连接、读取被拒等）返回 null。 */
    fun readContent(): ClipboardContent? = readRead().content

    /** 同 [readContent]，额外带出自写标记（跨进程抑制二次入库用）。 */
    fun readRead(): ClipboardRead {
        // binder 抖动/Shizuku 重启后重建一次会话再试；业务侧读不到就按不可用处理。
        repeat(2) { attempt ->
            try {
                return readOnceRead()
            } catch (t: Throwable) {
                session = null
                if (attempt == 1) {
                    Log.w(TAG, "shizuku clipboard read failed: ${t::class.simpleName} ${t.message}")
                }
            }
        }
        return ClipboardRead(null, false)
    }

    private fun readOnceRead(): ClipboardRead {
        val active = currentSession()
        val clip =
            when (active.method.parameterCount) {
                4 -> active.method.invoke(active.proxy, SHELL_PACKAGE, null, 0, 0)
                3 -> active.method.invoke(active.proxy, SHELL_PACKAGE, null, 0)
                else -> active.method.invoke(active.proxy, SHELL_PACKAGE, 0)
            } as? ClipData
        if (clip == null) {
            // 后台剪贴板轮询每 2s 读一次，空剪贴板是常态：不逐次落盘，否则一天数万条日志。
            return ClipboardRead(null, false)
        }
        val content = clip.toClipboardContent()
        if (content == null) {
            Log.w(TAG, "shizuku clipboard: unsupported item")
        }
        return ClipboardRead(content, clip.isSelfWritten())
    }

    /**
     * 按方法**真实签名**逐位补全 shell 身份参数并调用。
     *
     * 不能按参数个数猜：HyperOS 的 `setPrimaryClip` 是 5 参、`clearPrimaryClip` 是 4 参
     * （AOSP 版 + deviceId），旧代码的 `when(parameterCount)` 只覆盖 4/3/2 与 3/2/1，
     * 新签名落入 `else` 只传了 2/1 个参数，反射抛 `IllegalArgumentException expected 5/4, got 2/1`，
     * shell 写 / 清兜底随之静默失效（「复制后清空无效」）。
     *
     * [leading] 是调用方已知的头部参数（`setPrimaryClip` 的 ClipData）；其后按参数类型补：
     * 第一个 String 是 callingPackage（写 shell 包名）、后续 String 是 attributionTag（null）、
     * int / boolean / long 给零值、未知类型给 null。
     */
    private fun invokeWithShellArgs(
        method: Method,
        proxy: Any,
        vararg leading: Any?,
    ) {
        val types = method.parameterTypes
        val args =
            Array<Any?>(types.size) { i ->
                if (i < leading.size) {
                    leading[i]
                } else {
                    when (types[i]) {
                        String::class.java -> if (i == leading.size) SHELL_PACKAGE else null
                        java.lang.Integer.TYPE -> 0
                        java.lang.Boolean.TYPE -> false
                        java.lang.Long.TYPE -> 0L
                        else -> null
                    }
                }
            }
        method.invoke(proxy, *args)
    }

    /**
     * 以 shell 身份写剪贴板（应用直写失败时的兜底）。
     *
     * 注意语义差异：写入后剪贴板 owner 是 `com.android.shell`，个别应用会拒绝粘贴
     * 非前台应用来源的内容。所以调用方必须「直写优先」，这里只兜底。
     */
    fun writeContent(content: ClipboardContent): Boolean {
        val clip =
            when (content) {
                is ClipboardContent.Text -> {
                    runCatching {
                        ClipData.newPlainText("Luno", content.text).also { data ->
                            data.description.extras =
                                android.os.PersistableBundle().apply {
                                    putBoolean(ClipDescriptionExtras.SELF_WRITE, true)
                                    // 与直写路径同口径：一律打敏感标记，阻挡后台静默读取。
                                    putBoolean(ClipDescriptionExtras.IS_SENSITIVE, true)
                                }
                        }
                    }.getOrNull()
                }

                // 图片写入要求 URI 授权在 shell 侧，跨 uid 不可靠；这里只兜底文本。
                is ClipboardContent.Image -> {
                    null
                }
            } ?: return false
        repeat(2) { attempt ->
            try {
                val active = currentSession()
                val method = active.writeMethod ?: return false
                invokeWithShellArgs(method, active.proxy, clip)
                // shell 写入同样要打自写标记：否则监听读回这条内容会当成外部复制。
                (content as? ClipboardContent.Text)?.let { SelfWriteGuard.markText(it.text) }
                return true
            } catch (t: Throwable) {
                session = null
                if (attempt == 1) {
                    Log.w(TAG, "shizuku clipboard write failed: ${t::class.simpleName} ${t.message}")
                }
            }
        }
        return false
    }

    /**
     * 以 shell 身份清空剪贴板（后台应用直清被系统拒绝时的兜底）。
     *
     * 优先调 `clearPrimaryClip`；拿不到该方法（ROM 差异）或调用失败时写一段空文本，
     * 效果等同「不再有可粘贴内容」。返回是否确认执行。
     *
     * 与直清路径同口径：**先以 shell 身份读一次并与 [expected] 比对**，用户中途复制了
     * 别的内容就什么都不做——无脑清空等于把用户的剪贴板偷走。
     */
    fun clearClip(expected: String): Boolean {
        if (expected.isEmpty()) return false
        if ((readContent() as? ClipboardContent.Text)?.text != expected) return false
        repeat(2) { attempt ->
            try {
                val active = currentSession()
                val method = active.clearMethod ?: return@repeat
                invokeWithShellArgs(method, active.proxy)
                SelfWriteGuard.markText("")
                return true
            } catch (t: Throwable) {
                session = null
                if (attempt == 1) {
                    Log.w(TAG, "shizuku clipboard clear failed: ${t::class.simpleName} ${t.message}")
                }
            }
        }
        // 没有 clearPrimaryClip / 调用失败：写空文本与直清路径的兜底同义。
        return writeContent(ClipboardContent.Text(""))
    }

    /**
     * 以 shell 身份读取剪贴板图片的字节。
     *
     * 后台路径的 `ClipData` 是 shell uid 读出来的，URI 读授权落在 shell 侧，本进程
     * `contentResolver` 打不开；这里用 `content read` 把字节要回来，才能存成私有副本。
     */
    suspend fun readUriBytes(
        uri: android.net.Uri,
        maxBytes: Int,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val quoted = uri.toString().replace("'", "'\\''")
        when (
            val opened =
                ShizukuShellStream.openArgv(
                    "sh",
                    "-c",
                    "content read --uri '$quoted' 2>/dev/null",
                )
        ) {
            is ShizukuShellStream.OpenResult.Failure -> {
                Log.w(TAG, "shizuku read uri failed: ${opened.reason}")
                null
            }

            is ShizukuShellStream.OpenResult.Success -> {
                opened.session.use { session ->
                    runCatching { session.readBytes(maxBytes) }
                        .onFailure {
                            Log.w(TAG, "shizuku read uri bytes failed: ${it.message}")
                        }.getOrNull()
                }
            }
        }
    }
}
