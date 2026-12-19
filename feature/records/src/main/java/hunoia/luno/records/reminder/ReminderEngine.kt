package hunoia.luno.records.reminder

import android.content.Context
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 记录提醒（Entry / Todo）共用调度骨架。
 *
 * 收口生命周期与并发契约：
 * - 一域一个 IO 会话与一次性订阅闸（进程内只起一次 `startObserving`）；
 * - [lock] 让配置流重排与接收器重排串行化（闹钟 / 通知 / SharedPreferences 都落在这把锁下）；
 * - [rescheduleAll] 统一「加载配置失败只记日志、不重排」口径。
 *
 * 不承载域策略：「排哪些槽 / 哪些要取消 / 怎样补弹」留在各自 Scheduler（纯逻辑优先）。
 */
internal class ReminderEngine<T>(
    private val logName: String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observing = AtomicBoolean(false)

    val lock = Any()

    /** 订阅配置流：增删改 / 写入后按最新配置重排（幂等只起一次）。 */
    fun startObserving(
        context: Context,
        configFlow: Flow<T>,
        onConfig: suspend (Context, T) -> Unit,
    ) {
        if (!observing.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch {
            configFlow.collectLatest { config -> onConfig(app, config) }
        }
    }

    /** 入口：加载配置后重排（开机 / 应用更新 / 时间变化 / 应用打开）。 */
    fun rescheduleAll(
        context: Context,
        load: suspend () -> T?,
        onConfig: suspend (Context, T) -> Unit,
    ) {
        val app = context.applicationContext
        scope.launch {
            val config = runCatching { load() }.getOrNull()
            if (config == null) {
                LunoLog.w(LOG_TAG, "$logName reminder reschedule: config load failed")
                return@launch
            }
            onConfig(app, config)
        }
    }
}
