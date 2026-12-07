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
 * 一条笔记：纯文本（标题可空，正文即内容）。
 *
 * - [createdAtMillis] / [updatedAtMillis] 是录入与最近一次保存的时刻；列表按后者倒序。
 * - 删除走归档（[archived]），不物理删，归档项从默认列表隐藏、可在归档页恢复。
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
)

/** 笔记域投影（备份 DTO 与列表 / 详情的共同输入形态）。 */
@Serializable
@Keep
data class NoteConfig(
    val notes: List<Note> = emptyList(),
) {
    /** 默认列表：未归档，按最近更新倒序。 */
    val active: List<Note>
        get() = notes.filterNot { it.archived }.sortedByDescending { it.updatedAtMillis }

    /** 归档列表：最近归档优先（归档不改 updatedAt，按更新时间倒序即可）。 */
    val archivedNotes: List<Note>
        get() = notes.filter { it.archived }.sortedByDescending { it.updatedAtMillis }

    fun noteById(id: String): Note? = notes.firstOrNull { it.id == id }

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

/** 列表行标题：标题为空时退到正文首个非空行，仍为空给空串（调用方给「无标题」文案）。 */
fun Note.displayTitle(): String {
    title.trim().takeIf { it.isNotEmpty() }?.let { return it }
    return body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
}

/** 列表行摘要：正文里第一个非空行（标题占用的那行除外），单行截断。 */
fun Note.summaryText(): String {
    val titleLine = displayTitle()
    val bodyLine = body.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && it != titleLine }
        .orEmpty()
    return bodyLine.capCodePoints(NoteSummaryMaxChars)
}

/**
 * 瀑布流卡片正文预览：标题占用的那行不再重复，保留换行，按上限截断。
 *
 * 与 [summaryText] 的区别是「多行 + 更宽的上限」：卡片高度靠正文行数错落，
 * 截断只为防语义树里塞进整篇十万字，不作为版面主约束（UI 另有 `maxLines`）。
 */
fun Note.previewText(): String {
    val source = if (title.isBlank()) {
        // displayTitle() 用正文首个非空行当标题，预览里跳过同一行。
        val lines = body.lines()
        val first = lines.indexOfFirst { it.isNotBlank() }
        if (first < 0) "" else lines.drop(first + 1).joinToString("\n")
    } else {
        body
    }
    return source.trim().capCodePoints(NotePreviewMaxChars)
}

private const val NoteSummaryMaxChars = 80
private const val NotePreviewMaxChars = 240

private fun String.capCodePoints(max: Int): String {
    if (max <= 0) return ""
    if (codePointCount(0, length) <= max) return this
    val end = offsetByCodePoints(0, max)
    return substring(0, end)
}
