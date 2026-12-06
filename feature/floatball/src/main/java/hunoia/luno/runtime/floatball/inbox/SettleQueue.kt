package hunoia.luno.runtime.floatball.inbox

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

/**
 * 通知 settle 任务的有界队列（规则结果不走 settle）。
 *
 * 同 key 先取消旧的；达到 [SettleJobsMax] 时拒绝新任务，由调用方立即结算。
 * 只负责「有界 + 取消」，延时与回调由服务给；从 [CapsuleSlot] 抽出，避免槽位继续膨胀。
 */
internal class SettleQueue(
    private val launch: (suspend () -> Unit) -> Job,
) {
    private val jobs = LinkedHashMap<String, Job>()

    /** 返回 false = 队列已满，调用方应立即结算。 */
    fun schedule(key: String, delayMs: Long, block: suspend () -> Unit): Boolean {
        if (jobs.size >= SettleJobsMax) return false
        jobs.remove(key)?.cancel()
        jobs[key] = launch {
            delay(delayMs)
            jobs.remove(key)
            block()
        }
        return true
    }

    fun cancel(key: String) {
        jobs.remove(key)?.cancel()
    }

    fun clear() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }
}
