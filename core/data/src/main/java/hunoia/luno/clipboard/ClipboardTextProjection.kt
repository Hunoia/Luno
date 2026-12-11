package hunoia.luno.clipboard

import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.core.domain.ClipPools

/**
 * 剪贴板历史的**查询投影**：只能由 `:core:data` 往外发（本文件 internal 是编译期闸门）。
 *
 * 搜索面板 / 空态若各自读裸 `ClipboardHistory` 再拼一次，就等于多出一套查询口径：
 * 面板里删 / 固定一条后两处各自算一遍，谁先同步没有保证。投影留在这里当实现细节，
 * 出口只有 `ClipboardCenter.searchTexts` / `recentTexts`。
 */

/** 搜索池：固定文本与普通文本历史（均为文本、非空白），按存储顺序。 */
internal fun ClipboardHistory.searchPool(): ClipPools {
    val pinnedTexts =
        pinned
            .filter { it.kind == ClipKind.TEXT && it.text.isNotBlank() }
            .map { it.text }
    val historyTexts =
        unpinned
            .filter { it.kind == ClipKind.TEXT && it.text.isNotBlank() }
            .map { it.text }
    return ClipPools(pinned = pinnedTexts, history = historyTexts)
}

/**
 * 按记录时间取最近 [limit] 条文本（含固定项，不区分固定/非固定）。
 *
 * 空态剪贴只消费这一份：固定只是标记，不改变展示顺序；图片与空白文本不参与。
 * 显式按 [ClipboardEntry.time] 降序，避免依赖 `entries` 的存储顺序。
 */
internal fun ClipboardHistory.recentTextEntries(limit: Int): List<ClipboardEntry> =
    entries
        .asSequence()
        .filter { it.kind == ClipKind.TEXT && it.text.isNotBlank() }
        .sortedByDescending { it.time }
        .take(limit.coerceAtLeast(0))
        .toList()