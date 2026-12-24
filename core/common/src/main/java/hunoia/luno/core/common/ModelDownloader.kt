package hunoia.luno.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
                target.isFile && target.length() == spec.bytes && sha256Hex(target) == spec.sha256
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
        val conn = openHttpConnection(url, connectTimeoutMs = 20_000, readTimeoutMs = 60_000, maxRedirects = 10)
        try {
            val code = conn.responseCode
            require(code in 200..299) { "HTTP $code for $url" }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: spec.bytes
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    input.copyLimitedTo(output, maxBytes = spec.bytes) { read ->
                        onBytes((read.toFloat() / totalBytes * spec.bytes).toLong().coerceAtMost(spec.bytes))
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        require(part.length() == spec.bytes) {
            "size mismatch ${spec.name}: ${part.length()} != ${spec.bytes}"
        }
        require(sha256Hex(part) == spec.sha256) { "sha256 mismatch ${spec.name}" }
        if (target.exists()) target.delete()
        require(part.renameTo(target)) { "rename failed ${spec.name}" }
        if (part.exists()) part.delete()
    }

    /** 流式计算文件 sha256（小写十六进制）。 */
    fun sha256(file: File): String = sha256Hex(file)
}
