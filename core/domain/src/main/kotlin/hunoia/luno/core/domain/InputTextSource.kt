package hunoia.luno.core.domain

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 「输入文本」动作的取值来源：固定文本 / 剪贴板 / 当前时间 / 当前日期 / 日期时间。
 *
 * [id] 是落盘参数值（`StoredAction.params["source"]`），改动等于重建存储。
 * 缺省 / 未知一律回退 [TEXT]：识别规则「输入到输入框」只写 `text` 参数，不带 source。
 */
enum class InputTextSource(val id: String) {
    TEXT("text"),
    CLIPBOARD("clipboard"),
    TIME("time"),
    DATE("date"),
    DATETIME("datetime"),
    ;

    companion object {
        fun fromId(id: String?): InputTextSource = entries.firstOrNull { it.id == id } ?: TEXT
    }
}

private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val DateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val DateTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/**
 * 把来源解析成真正要写入的文本；null = 没有可插入的内容（调用方据此给提示）。
 *
 * 纯函数：剪贴板由调用方先读好传进来，时间由 [now] 传入，方便单测钉住格式与空值语义。
 */
fun InputTextSource.resolve(
    text: String,
    clipboard: String?,
    now: LocalDateTime,
): String? = when (this) {
    InputTextSource.TEXT -> text.takeIf { it.isNotBlank() }
    InputTextSource.CLIPBOARD -> clipboard?.takeIf { it.isNotBlank() }
    InputTextSource.TIME -> now.format(TimeFormat)
    InputTextSource.DATE -> now.format(DateFormat)
    InputTextSource.DATETIME -> now.format(DateTimeFormat)
}
