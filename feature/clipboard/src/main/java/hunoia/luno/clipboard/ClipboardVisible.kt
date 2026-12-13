package hunoia.luno.clipboard.ui

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.ClipboardViewMode
import hunoia.luno.config.model.orderedFor

/**
 * 剪贴板页可见条目：先按显示模式（全部 / 仅文本 / 仅图片）过滤，再按查询跨类型匹配，
 * 最后固定项置顶（由 [orderedFor] 统一口径）。
 *
 * 纯函数（无 Compose / 平台依赖），页面只读结果；排序与筛选口径由
 * `ClipboardVisibleTest` 锁定。
 */
fun clipboardVisibleEntries(
    entries: List<ClipboardEntry>,
    query: String,
    viewMode: ClipboardViewMode,
): List<ClipboardEntry> {
    val q = query.trim()
    return ClipboardHistory(entries).orderedFor(viewMode).filter { q.isEmpty() || it.matchesQuery(q) }
}

/** 单条记录是否命中查询（跨类型搜索用：文本查正文，图片查 mime）。 */
fun ClipboardEntry.matchesQuery(query: String): Boolean = when (kind) {
    ClipKind.TEXT -> text.contains(query, ignoreCase = true)
    ClipKind.IMAGE -> mime?.contains(query, ignoreCase = true) == true
}
