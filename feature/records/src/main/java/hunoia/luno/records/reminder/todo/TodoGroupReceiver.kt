package hunoia.luno.records.reminder.todo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 待办组周期闹钟接收器：到点补生成到期组卡并重排子项提醒。 */
class TodoGroupReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TodoGroupScheduler.ACTION_GENERATE) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TodoGroupScheduler.generateNow(app)
            } catch (e: Exception) {
                LunoLog.w(LOG_TAG, "todo group generate failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
