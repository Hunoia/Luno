package hunoia.luno.core.backup

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 备份文件名模板渲染（纯函数，可在纯 JVM 验证）。
 *
 * 占位符统一用花括号，避免用户正文里的字母（如 `summary` 里的 `mm`）被误替换：
 * - `{yyyy}` 4 位年、`{yy}` 2 位年；
 * - `{MM}` 月、`{dd}` 日；
 * - `{HH}` 时（24 小时制）、`{mm}` 分、`{ss}` 秒；
 * - `{name}` 应用名。
 *
 * 未知占位符原样保留；渲染后清洗文件名非法字符、限长，并保证以 `.zip` 结尾
 * （模板里自带的 `.zip` 不会重复追加）。渲染为空时回退到带时间戳的默认名。
 */
object BackupFileNameTemplate {
    /** 文件名主体（不含扩展名）长度上限。 */
    private const val MAX_BASE_LENGTH = 96

    private const val ZIP_SUFFIX = ".zip"

    private val ILLEGAL_CHARS = charArrayOf('\\', '/', ':', '*', '?', '"', '<', '>', '|')

    fun render(
        template: String,
        appName: String,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val time = Instant.ofEpochMilli(nowMs).atZone(zone)
        val base = substitute(template, appName, time).let(::sanitize)
        val safeBase = base.ifBlank { "luno-backup-${compactStamp(time)}" }
        return if (safeBase.endsWith(ZIP_SUFFIX, ignoreCase = true)) safeBase else "$safeBase$ZIP_SUFFIX"
    }

    private fun substitute(
        template: String,
        appName: String,
        time: ZonedDateTime,
    ): String {
        val out = StringBuilder(template.length + 8)
        var i = 0
        while (i < template.length) {
            val c = template[i]
            if (c == '{') {
                val end = template.indexOf('}', i + 1)
                if (end > i) {
                    val token = template.substring(i + 1, end)
                    val replacement = tokenValue(token, appName, time)
                    if (replacement != null) {
                        out.append(replacement)
                        i = end + 1
                        continue
                    }
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    private fun tokenValue(
        token: String,
        appName: String,
        time: ZonedDateTime,
    ): String? = when (token) {
        "yyyy" -> "%04d".format(time.year)
        "yy" -> "%02d".format(time.year % 100)
        "MM" -> "%02d".format(time.monthValue)
        "dd" -> "%02d".format(time.dayOfMonth)
        "HH" -> "%02d".format(time.hour)
        "mm" -> "%02d".format(time.minute)
        "ss" -> "%02d".format(time.second)
        "name" -> appName
        else -> null
    }

    private fun compactStamp(time: ZonedDateTime): String = "%04d%02d%02d-%02d%02d%02d".format(
        time.year,
        time.monthValue,
        time.dayOfMonth,
        time.hour,
        time.minute,
        time.second,
    )

    private fun sanitize(raw: String): String {
        val cleaned = StringBuilder(raw.length)
        raw.forEach { ch ->
            when {
                ch in ILLEGAL_CHARS -> cleaned.append('-')
                ch.code < 0x20 -> Unit
                else -> cleaned.append(ch)
            }
        }
        return cleaned.toString()
            .trim()
            .trimEnd('.', ' ')
            .take(MAX_BASE_LENGTH)
            .trim()
            .trimEnd('.', ' ')
    }
}
