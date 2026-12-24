package hunoia.luno.core.common

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

/** 响应体超过调用方声明的上限；由调用方映射成失败 / 回退，不把整份内容读进内存。 */
class HttpTooLargeException(
    val limitBytes: Long,
) : Exception("response exceeds $limitBytes bytes")

/** 重定向目标被调用方拒绝（例如短链跳到内网地址）。 */
class HttpRedirectBlockedException(
    val url: String,
) : Exception("redirect blocked: $url")

/**
 * 共享的 `HttpURLConnection` 连接入口：统一超时、手动跟随重定向（307/308 可靠）、
 * 关闭中间连接；调用方负责最终连接的 `disconnect()` 与状态码判定。
 *
 * [allowRedirect] 在每次跳转前检查目标 URL；返回 false 时抛 [HttpRedirectBlockedException]。
 */
fun openHttpConnection(
    url: String,
    connectTimeoutMs: Int,
    readTimeoutMs: Int,
    headers: Map<String, String> = emptyMap(),
    maxRedirects: Int = 10,
    allowRedirect: (String) -> Boolean = { true },
): HttpURLConnection {
    var current = url
    var redirects = 0
    while (true) {
        val conn =
            (URL(current).openConnection() as HttpURLConnection).apply {
                this.connectTimeout = connectTimeoutMs
                this.readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                requestMethod = "GET"
                headers.forEach { (name, value) -> setRequestProperty(name, value) }
            }
        val code =
            try {
                conn.responseCode
            } catch (t: Throwable) {
                conn.disconnect()
                throw t
            }
        if (code in 300..399) {
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            check(!location.isNullOrBlank()) { "redirect $code without Location: $current" }
            if (++redirects > maxRedirects) error("too many redirects: $url")
            val next = URL(URL(current), location).toString()
            if (!allowRedirect(next)) throw HttpRedirectBlockedException(next)
            current = next
            continue
        }
        return conn
    }
}

/** 有上限地读完流；超过 [maxBytes] 立即抛 [HttpTooLargeException]。 */
fun InputStream.readLimitedBytes(maxBytes: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) throw HttpTooLargeException(maxBytes)
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** 有上限地把流拷贝到 [output]，每读一块回调累计字节数；超过 [maxBytes] 立即中止。 */
fun InputStream.copyLimitedTo(
    output: OutputStream,
    maxBytes: Long,
    onBytes: (Long) -> Unit = {},
) {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) throw HttpTooLargeException(maxBytes)
        output.write(buffer, 0, read)
        onBytes(total)
    }
}

/** 解析 `Content-Type` 里的 charset；缺失 / 非法回退 UTF-8。 */
fun httpCharsetOf(contentType: String?): Charset {
    if (contentType != null) {
        val marker = "charset="
        val index = contentType.lowercase().indexOf(marker)
        if (index >= 0) {
            val name =
                contentType.substring(index + marker.length)
                    .trim()
                    .substringBefore(';')
                    .trim('"', ' ')
            runCatching { return Charset.forName(name) }
        }
    }
    return Charsets.UTF_8
}
