package hunoia.luno.clipboard

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry

/**
 * 剪贴板页可见条目：先按页面偏好隐藏图片，再按查询跨类型匹配，最后固定项置顶。
 *
 * 纯函数（无 Compose / 平台依赖），页面只读结果；排序与筛选口径由
 * `ClipboardVisibleTest` 锁定。
 */
fun clipboardVisibleEntries(
    entries: List<ClipboardEntry>,
    query: String,
    hideImages: Boolean,
): List<ClipboardEntry> {
    val q = query.trim()
    val filtered = entries
        .filter { !(hideImages && it.kind == ClipKind.IMAGE) }
        .filter { q.isEmpty() || it.matchesQuery(q) }
    return filtered.filter { it.pinned } + filtered.filterNot { it.pinned }
}

/** 单条记录是否命中查询（跨类型搜索用：文本查正文，图片查 mime）。 */
fun ClipboardEntry.matchesQuery(query: String): Boolean = when (kind) {
    ClipKind.TEXT -> text.contains(query, ignoreCase = true)
    ClipKind.IMAGE -> mime?.contains(query, ignoreCase = true) == true
}
