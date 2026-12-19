package hunoia.luno.records.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import hunoia.luno.bridge.system.AlarmScheduler

/**
 * 记录提醒（Entry / Todo）共用闹钟口：与 [AlarmScheduler] 对接的唯一封装。
 *
 * 只收口「挂闹钟 / 取消闹钟 / 构造广播 PendingIntent」的样板；排哪些槽、何时取消由
 * 各域的 Scheduler 决定。
 */
internal object ReminderAlarms {

    fun set(context: Context, triggerMillis: Long, pendingIntent: PendingIntent, tag: String) {
        AlarmScheduler.setExactFallback(context, triggerMillis, pendingIntent, tag)
    }

    fun cancel(context: Context, pendingIntent: PendingIntent) {
        AlarmScheduler.cancel(context, pendingIntent)
    }

    fun broadcast(
        context: Context,
        receiver: Class<*>,
        requestCode: Int,
        configure: Intent.() -> Unit,
    ): PendingIntent {
        val intent = Intent(context, receiver).apply(configure)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
