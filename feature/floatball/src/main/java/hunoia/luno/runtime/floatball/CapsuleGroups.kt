package hunoia.luno.runtime.floatball

import hunoia.luno.runtime.floatball.inbox.BallItem
import hunoia.luno.runtime.floatball.inbox.NotificationItem

/**
 * 分组展开集合的收敛：某应用只剩一条通知后把包名摘掉，下次来第二条时不自动展开。
 *
 * 纯函数（从 [BallCapsuleWindow] 抽出），可 JVM 单测。
 */
internal fun pruneExpandedGroups(expanded: Set<String>, items: List<BallItem>): Set<String> {
    if (expanded.isEmpty()) return expanded
    val counts = HashMap<String, Int>()
    for (item in items) {
        if (item is NotificationItem) counts.merge(item.packageName, 1, Int::plus)
    }
    return expanded.filterTo(HashSet()) { (counts[it] ?: 0) > 1 }
}
