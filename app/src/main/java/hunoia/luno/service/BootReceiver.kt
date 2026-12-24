package hunoia.luno.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hunoia.luno.core.AppContext
import hunoia.luno.launch.PackageControl
import hunoia.luno.records.reminder.RecordReminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 开机自启：拉起保活与悬浮球两个常驻前台服务。
 *
 * 判定逻辑与「应用更新后恢复」共用 [ServiceAutoStart] ——
 * 两处各写一份判断迟早漂移（开机拉起、更新后不拉起）。
 *
 * 只认解锁后的 BOOT_COMPLETED：应用数据全在 CE 存储（无 deviceProtectedStorage），
 * 锁屏期（LOCKED_BOOT_COMPLETED / directBootAware）读不到任何配置，只剩
 * 「未解锁被拉起 → 读 CE 崩溃 → START_STICKY 反复重启」的风险，没有收益。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // goAsync 保证 IO 里读盘 + startForegroundService 完成前进程不被回收。
            val scope = AppContext.applicationScope
            if (scope != null) {
                val pending = goAsync()
                scope.launch(Dispatchers.IO) {
                    try {
                        ServiceAutoStart.restoreBlocking(context.applicationContext)
                    } finally {
                        pending.finish()
                    }
                }
            } else {
                ServiceAutoStart.restore(context)
            }
            // 记录提醒闹钟不跨重启（AlarmManager 在重启后清空），开机重建；
            // 补弹由各域调度器负责（标记还在且已过期 → 静默补一条通知）。
            RecordReminders.rescheduleAll(context)
            // 一键冻结名单里的已卸载包：开机清理一次；页面进入时还会再兜一次。
            AppContext.applicationScope?.launch(Dispatchers.IO) {
                runCatching { PackageControl.pruneUninstalledFromOneKey() }
            }
        }
    }
}
