package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 快搜快照标题上限（够长但不撑爆 Binder 事务）；与列表卡片的降级标题同口径。 */
private const val SearchTitleMaxChars = 120

/** 快搜快照摘要上限：既是展示副标题，也是面板本地匹配的文本窗口。 */
private const val SearchExcerptMaxChars = 240

/**
 * 一条可跨进程传递的笔记检索快照（不可变）：id / 展示标题 / 正文摘要 / 更新时间。
 *
 * 摘要只服务匹配与副标题，不参与阅读渲染；「什么算正文」的唯一口径仍在
 * `:feature:notes` 的 markdown 纯文本（这里只做轻量去行首标记）。
 */
@Serializable
@Keep
data class NoteSearchHit(
    val id: String,
    val title: String,
    val snippet: String,
    val updatedAtMillis: Long,
)

/** 快搜快照结果：成功带快照；失败必须带因（architecture §12.1，不静默降级）。 */
sealed interface NotesReadResult {
    data class Success(val notes: List<NoteSearchHit>) : NotesReadResult

    data class Failure(val reason: String) : NotesReadResult
}

/**
 * 笔记只读查询端口：快搜面板跑在 `:service`，笔记 Room 只在主进程打开
 * （architecture §11.7），因此跨进程只传查询条件 / 结果快照（§6）。
 *
 * 实现在 `:core:data` 的 `NotesReadClient`（主进程直读、`:service` bind AIDL）；
 * 未安装时返回 [NotesReadResult.Failure]，调用方留因、不阻塞其他搜索来源。
 */
interface NotesReadPort {
    /** 最近更新的未归档笔记快照（置顶优先、按更新时间倒序），最多 [limit] 条。 */
    suspend fun recent(limit: Int): NotesReadResult
}

/** 进程级安装点：`:app` 在 `Application.onCreate` 注入实现（两个进程都会走到，实现自己判进程）。 */
object NotesReadPorts {

    @Volatile
    private var installed: NotesReadPort? = null

    fun install(port: NotesReadPort?) {
        installed = port
    }

    val current: NotesReadPort
        get() = installed ?: UnavailableNotesReadPort

    private object UnavailableNotesReadPort : NotesReadPort {
        override suspend fun recent(limit: Int): NotesReadResult = NotesReadResult.Failure("notes read port not installed")
    }
}

/** 快搜展示标题：显式标题原样；空则退到正文首个非空行（去轻量行首标记）。 */
fun Note.searchDisplayTitle(): String {
    title.trim().takeIf { it.isNotEmpty() }?.let { return it.capCodePoints(SearchTitleMaxChars) }
    return body.lineSequence()
        .map { it.trim().stripLineMarkers() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
        .capCodePoints(SearchTitleMaxChars)
}

/** 快搜正文摘要：逐行去行首标记后压成一段，供面板匹配与副标题（不写回正文）。 */
fun Note.searchExcerpt(): String {
    var inFence = false
    val text = body.lineSequence()
        .mapNotNull { raw ->
            val line = raw.trim()
            // 围栏代码块整体跳过：代码行对搜索/副标题没有阅读价值，也不算正文。
            if (line.startsWith("```") || line.startsWith("~~~")) {
                inFence = !inFence
                return@mapNotNull null
            }
            if (inFence || line == "---") return@mapNotNull null
            line.stripLineMarkers().trim().ifEmpty { null }
        }
        .joinToString(" ")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
    return text.capCodePoints(SearchExcerptMaxChars)
}

/**
 * 去掉 Markdown 行首块级标记（标题 `#`、引用 `>`、列表符号、任务框、有序编号）：
 * 只用于搜索展示，不做完整 Markdown 解析（那是 `:feature:notes` 的职责）。
 */
private fun String.stripLineMarkers(): String = replace(Regex("""^(?:#{1,6}\s+|>+\s*|[-*+]\s+(?:\[[ xX]]\s+)?|\d{1,9}[.)]\s+)"""), "")

private fun String.capCodePoints(max: Int): String {
    if (max <= 0) return ""
    if (codePointCount(0, length) <= max) return this
    return substring(0, offsetByCodePoints(0, max))
}
