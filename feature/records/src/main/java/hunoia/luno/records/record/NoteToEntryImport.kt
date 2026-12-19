package hunoia.luno.records.record

import hunoia.luno.config.model.records.EntryMaxTextLength
import hunoia.luno.config.model.records.Note

/** 一条导入随记的转换结果：[truncated] = true 表示正文超出随记事件上限被截断。 */
internal data class NoteToEntryImport(
    val text: String,
    val truncated: Boolean,
)

/**
 * 笔记 → 随记事件正文（纯函数，不改模型）：
 * - 标题与正文都空 → null（不落空事件）；
 * - 两者都有 → 标题 + 空行 + 正文；只有一项 → 取该项；
 * - 超过 [EntryMaxTextLength] 截断并标记，调用方提示用户。
 */
internal fun noteToEntryImport(note: Note): NoteToEntryImport? {
    val title = note.title.trim()
    val body = note.body.trim()
    val combined = when {
        title.isEmpty() && body.isEmpty() -> return null
        title.isEmpty() -> body
        body.isEmpty() -> title
        else -> "$title\n\n$body"
    }
    val truncated = combined.length > EntryMaxTextLength
    return NoteToEntryImport(text = combined.take(EntryMaxTextLength), truncated = truncated)
}
