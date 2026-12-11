package hunoia.luno.core.domain

/**
 * 剪贴板搜索池：固定文本与普通历史文本，均按存储顺序（最近在前）。
 *
 * 唯一产出方是 `ClipboardCenter.searchTexts`；搜索层只把它当输入，不直接读存储，
 * 面板删 / 固定一条后下一次搜索立刻同步，不会出现第二份剪贴板历史。
 * 顺序不参与语义：匹配层统一按匹配度排序，固定只是标记。
 */
data class ClipPools(
    val pinned: List<String> = emptyList(),
    val history: List<String> = emptyList(),
)
