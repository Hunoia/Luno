package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 标题长度上限（与正文分开计，列表行按可见宽度截断，这里只防手滑粘贴巨串）。 */
const val NoteMaxTitleLength = 200

/**
 * 正文长度上限：笔记是「大量长文」场景，按 10 万字（约 200KB UTF-8）一条封顶。
 * 上限存在只为防误粘贴，不参与任何分页 / 分段逻辑（正文整体存取）。
 */
const val NoteMaxBodyLength = 100_000

/** 笔记条数上限（含归档）：防误导入把库撑爆，导出 / 恢复时按此闸拒收。 */
const val NoteMaxCount = 5_000

/**
 * 一条笔记：Markdown 源码（标题可空，正文即内容；渲染在 `:feature:records`，存储仍是整段文本）。
 *
 * - [createdAtMillis] / [updatedAtMillis] 是录入与最近一次保存的时刻；列表按后者倒序。
 * - 删除分两级：默认归档（[archived]），归档项从默认列表隐藏、可在归档页恢复；
 *   归档页可再物理删除（[NoteConfig.withoutNote]），删除后不可恢复。
 *
 * 存储是 Room（见 `:core:data` 的 `notes/`），本模型只描述当前形状：
 * 1.7 起不做旧数据兼容（architecture §11.2），缺字段回落默认、不认识的旧键丢弃。
 */
@Serializable
@Keep
data class Note(
    val id: String,
    val title: String = "",
    val body: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val archived: Boolean = false,
    /** 置顶：默认列表排在前面（组内仍按最近更新倒序）；归档项不参与置顶。 */
    val pinned: Boolean = false,
)

/** 笔记域投影（备份 DTO 与列表 / 详情的共同输入形态）。 */
@Serializable
@Keep
data class NoteConfig(
    val notes: List<Note> = emptyList(),
) {
    /** 默认列表：未归档，置顶在前，组内按最近更新倒序。 */
    val active: List<Note>
        get() = notes
            .filterNot { it.archived }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAtMillis })

    /** 归档列表：最近归档优先（归档不改 updatedAt，按更新时间倒序即可）。 */
    val archivedNotes: List<Note>
        get() = notes.filter { it.archived }.sortedByDescending { it.updatedAtMillis }

    fun noteById(id: String): Note? = notes.firstOrNull { it.id == id }

    /**
     * 页内搜索：标题或正文包含关键词（忽略大小写），只搜未归档项。
     *
     * 与列表同一排序（[active]）：搜索不改变「最近 / 置顶优先」的阅读顺序。
     * 正文最多 10 万字，个人量级（≤ 5000 条）内存 `contains` 足够，不建索引。
     */
    fun searchNotes(query: String): List<Note> {
        val keyword = query.trim()
        if (keyword.isEmpty()) return emptyList()
        return active.filter { note ->
            note.title.contains(keyword, ignoreCase = true) ||
                note.body.contains(keyword, ignoreCase = true)
        }
    }

    // ---------- 写入（纯函数，供门面与测试共用） ----------

    /** 新增或原位替换一条笔记；超出 [NoteMaxCount] 时拒绝新增并返回 null。 */
    fun withNote(note: Note): NoteConfig? {
        val index = notes.indexOfFirst { it.id == note.id }
        if (index < 0 && notes.size >= NoteMaxCount) return null
        val next = if (index < 0) notes + note else notes.toMutableList().also { it[index] = note }
        return NoteConfig(next)
    }

    /** 归档 / 恢复；找不到时返回原配置（幂等）。 */
    fun withArchived(noteId: String, archived: Boolean): NoteConfig {
        val index = notes.indexOfFirst { it.id == noteId }
        if (index < 0) return this
        val next = notes.toMutableList()
        next[index] = next[index].copy(archived = archived)
        return NoteConfig(next)
    }

    /** 置顶 / 取消置顶；找不到时返回原配置（幂等）。 */
    fun withPinned(noteId: String, pinned: Boolean): NoteConfig {
        val index = notes.indexOfFirst { it.id == noteId }
        if (index < 0) return this
        val next = notes.toMutableList()
        next[index] = next[index].copy(pinned = pinned)
        return NoteConfig(next)
    }

    /** 物理删除一条笔记；找不到时返回原配置（幂等，供归档页永久删除）。 */
    fun withoutNote(noteId: String): NoteConfig {
        if (notes.none { it.id == noteId }) return this
        return NoteConfig(notes.filterNot { it.id == noteId })
    }
}

/**
 * 归一化：去首尾空白、按上限截断。
 *
 * 长度按 `codePointCount` 计而不是 `length`：emoji 这类代理对按一个字算，
 * 截断落在代理对中间会产生半个字符。
 */
fun Note.normalized(): Note = copy(
    title = title.trim().capCodePoints(NoteMaxTitleLength),
    body = body.trim().capCodePoints(NoteMaxBodyLength),
)

private fun String.capCodePoints(max: Int): String {
    if (max <= 0) return ""
    if (codePointCount(0, length) <= max) return this
    val end = offsetByCodePoints(0, max)
    return substring(0, end)
}
