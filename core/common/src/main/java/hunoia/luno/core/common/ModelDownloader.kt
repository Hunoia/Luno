package hunoia.luno.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 通用模型文件下载器（OCR / 抠图共用）：把一组 [Spec] 拉到 [dir]，逐个 sha256 校验后原子落盘。
 *
 * 纯 IO（[Dispatchers.IO]），已有的同 sha 文件跳过；进度经 [onProgress] 回调 0..1。
 */
object ModelDownloader {

    /** 一个待下载模型文件：文件名、候选 URL（按顺序尝试，国内镜像优先）、sha256、服务端字节数。 */
    data class Spec(
        val name: String,
        val urls: List<String>,
        val sha256: String,
        val bytes: Long,
    )

    /** 确保 [specs] 都在 [dir] 中就绪。返回 true = 全部成功且文件存在。 */
    suspend fun ensure(
        dir: File,
        specs: List<Spec>,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.isDirectory && !dir.mkdirs()) error("无法创建模型目录：$dir")
            val pending = specs.filterNot { spec ->
                val target = File(dir, spec.name)
                target.isFile && target.length() == spec.bytes && sha256(target) == spec.sha256
            }
            val total = pending.sumOf { it.bytes }.coerceAtLeast(1L)
            var done = 0L
            for (spec in pending) {
                downloadOne(dir, spec) { fileDone ->
                    onProgress(((done + fileDone).toFloat() / total).coerceIn(0f, 1f))
                }
                done += spec.bytes
            }
            onProgress(1f)
            specs.all { File(dir, it.name).isFile }
        }.getOrDefault(false)
    }

    private fun downloadOne(
        dir: File,
        spec: Spec,
        onBytes: (Long) -> Unit,
    ) {
        var lastError: Throwable? = null
        for (url in spec.urls) {
            try {
                downloadFrom(dir, spec, url, onBytes)
                return
            } catch (failure: Throwable) {
                lastError = failure
            }
        }
        throw lastError ?: IllegalStateException("无可用的下载源：${spec.name}")
    }

    private fun downloadFrom(
        dir: File,
        spec: Spec,
        url: String,
        onBytes: (Long) -> Unit,
    ) {
        val target = File(dir, spec.name)
        val part = File(dir, "${spec.name}.part")
        part.delete()
        // 手动跟随重定向：不同 CDN / 镜像会返回 302/307/308（含跨主机），
        // HttpURLConnection 自带的跟随对 307/308 不可靠，这里统一自己处理。
        var current = url
        var redirects = 0
        while (true) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                requestMethod = "GET"
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    require(!location.isNullOrBlank()) { "redirect $code without Location: $current" }
                    if (++redirects > 10) error("too many redirects: ${spec.name}")
                    current = URL(URL(current), location).toString()
                    continue
                }
                require(code in 200..299) { "HTTP $code for $current" }
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: spec.bytes
                var read = 0L
                conn.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            read += n
                            onBytes((read.toFloat() / totalBytes * spec.bytes).toLong().coerceAtMost(spec.bytes))
                        }
                    }
                }
                break
            } finally {
                conn.disconnect()
            }
        }
        require(part.length() == spec.bytes) {
            "size mismatch ${spec.name}: ${part.length()} != ${spec.bytes}"
        }
        require(sha256(part) == spec.sha256) { "sha256 mismatch ${spec.name}" }
        if (target.exists()) target.delete()
        require(part.renameTo(target)) { "rename failed ${spec.name}" }
        if (part.exists()) part.delete()
    }

    /** 流式计算文件 sha256（小写十六进制）。 */
    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
