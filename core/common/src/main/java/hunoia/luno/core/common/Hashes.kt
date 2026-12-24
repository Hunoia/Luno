package hunoia.luno.core.common

import java.io.File
import java.security.MessageDigest

/** 流式计算文件 SHA-256（小写十六进制）。 */
fun sha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            md.update(buffer, 0, read)
        }
    }
    return md.digest().toHex()
}

/** 计算字节数组 SHA-256（小写十六进制）。 */
fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

/** 取 SHA-256 前 [bytes] 个字节的十六进制前缀（用于内容指纹，不落原文）。 */
fun sha256PrefixHex(
    raw: String,
    bytes: Int = 8,
): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.copyOfRange(0, bytes.coerceIn(0, digest.size)).toHex()
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
