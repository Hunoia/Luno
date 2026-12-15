package hunoia.luno.notes.markdown

import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.Document
import org.commonmark.node.Node
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

/**
 * 笔记正文的 Markdown 解析入口（`:feature:records` 内唯一解析器）。
 *
 * - 打开 source spans：实时预览要靠 `SourceSpan.getInputIndex()` 定位 / 隐藏语法标记；
 * - 只开用得到的 GFM 扩展（表格 / 删除线 / 任务列表 / 裸链接），不做 HTML 渲染；
 * - [parseCached] 是单条文本缓存：实时预览每帧都会调用，阅读模式与列表摘要共用同一次解析。
 *
 * 解析器本身无状态、线程安全；缓存读写同步，允许主线程（预览变换）与 Default 线程（阅读页）共用。
 */
internal object MarkdownParser {

    private val parser: Parser = Parser
        .builder()
        .extensions(
            listOf(
                TablesExtension.create(),
                StrikethroughExtension.create(),
                TaskListItemsExtension.create(),
                AutolinkExtension.create(),
            ),
        )
        .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
        .build()

    /**
     * 解析缓存上限：列表 / 归档页一屏十几张卡各自解析，单槽缓存会被来回冲掉
     * （卡片 A 解析 → 卡片 B 解析 → 卡片 A 重组时又解析一遍），所以用小型 LRU。
     */
    private const val CacheMaxEntries = 16

    /** 源码字符预算：阅读页会缓存整篇正文（≤10 万字），单条大文不能把整张表挤空。 */
    private const val CacheMaxSourceChars = 200_000

    private val cache = object : LinkedHashMap<String, Document>(CacheMaxEntries, 0.75f, true) {}

    private var cachedSourceChars = 0

    fun parse(text: String): Document = parser.parse(text) as Document

    /** 命中缓存：正文没变时不重复解析；返回的 AST 只读，多个调用方共用安全。 */
    @Synchronized
    fun parseCached(text: String): Document {
        cache[text]?.let { return it }
        val document = parse(text)
        cache[text] = document
        cachedSourceChars += text.length
        // 超预算从最旧开始淘汰，至少保留刚写入的一条（否则返回到手就被丢了）。
        while (cache.size > 1 && (cache.size > CacheMaxEntries || cachedSourceChars > CacheMaxSourceChars)) {
            val eldest = cache.entries.iterator().next()
            cache.remove(eldest.key)
            cachedSourceChars -= eldest.key.length
        }
        return document
    }
}

/** 按源顺序遍历直接子节点。 */
internal fun Node.children(): Sequence<Node> = generateSequence(firstChild) { it.next }

/** 节点在原文中的起始下标；没有 source span 时为 -1（未开启 / 自定义节点）。 */
internal fun Node.sourceStart(): Int = sourceSpans.firstOrNull()?.inputIndex ?: -1

/** 节点在原文中的结束下标（不含）；没有 source span 时为 -1。 */
internal fun Node.sourceEnd(): Int = sourceSpans.lastOrNull()?.let { it.inputIndex + it.length } ?: -1
