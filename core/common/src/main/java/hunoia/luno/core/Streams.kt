package hunoia.luno.core

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * 有上限地读取输入流：超过 [maxBytes] 立即失败，避免导入外部文件时先 `readBytes()`
 * 把整份读进内存再检查大小（大文件直接 OOM）。
 */
fun InputStream.readBytesLimited(maxBytes: Int): ByteArray {
    require(maxBytes >= 0) { "maxBytes must be >= 0" }
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) throw IllegalArgumentException("input exceeds $maxBytes bytes")
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
