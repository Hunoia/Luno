package hunoia.luno.core

import java.util.Locale

/**
 * 字节数的展示口径：B / KB / MB 三段，默认保留一位小数。
 *
 * UI 只负责决定小数位，不再各写一套阈值与格式串。
 */
fun formatByteSize(bytes: Long, fractionDigits: Int = 1): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.${fractionDigits}f KB", kb)
    return String.format(Locale.US, "%.${fractionDigits}f MB", kb / 1024.0)
}
