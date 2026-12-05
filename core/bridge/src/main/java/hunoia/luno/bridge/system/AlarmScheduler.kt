package hunoia.luno.bridge.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog

/**
 * 一次性精确闹钟的平台机械层（唯一实现）。
 *
 * 只收口与「策略」无关的样板：精确闹钟档位（API 31+ 查权限、[SecurityException] 降级为
 * 非精确）与取消。何时触发、补弹、推迟状态等域逻辑仍归各调用方的 Scheduler。
 * 属于平台边界（`:core:bridge`），供任意 feature 复用，不含任何记录域语义。
 */
object AlarmScheduler {

    /**
     * 精确闹钟优先：无 `SCHEDULE_EXACT_ALARM` 权限或抛 [SecurityException] 时
     * 降级 [AlarmManager.setAndAllowWhileIdle]——宁可晚到也不丢提醒。
     */
    // MissingPermission：SCHEDULE_EXACT_ALARM 已在 manifest 声明，调用前查 canScheduleExactAlarms()，
    // 无权限时走非精确分支；lint 看不到这个前置判断。
    @android.annotation.SuppressLint("MissingPermission")
    fun setExactFallback(
        context: Context,
        triggerMillis: Long,
        pendingIntent: PendingIntent,
        label: String,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        try {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (e: SecurityException) {
            LunoLog.w(LOG_TAG, "$label exact alarm denied, fallback: ${e.message}")
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        }
    }

    /** 取消闹钟；PendingIntent 未挂过时系统 API 本身幂等，这里只兜服务获取失败。 */
    fun cancel(context: Context, pendingIntent: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(pendingIntent) }
    }
}
