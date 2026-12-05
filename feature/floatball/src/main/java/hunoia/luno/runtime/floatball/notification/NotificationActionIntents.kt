package hunoia.luno.runtime.floatball.notification

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import java.util.LinkedHashMap

/**
 * 通知快捷动作的 runtime 侧旁路。
 *
 * `NotificationPulse` / `NotificationItem` 在纯 JVM 契约层，不能带 `PendingIntent` /
 * `RemoteInput`；胶囊按「通知 key + 动作下标」从这里取。与 [NotificationContentIntents]
 * 同构：只在 `:service` 进程内使用，按 LRU 上限收敛，不跟系统通知是否还在通知栏走。
 */
object NotificationActionIntents {

    /** 每条通知最多缓存的动作数：胶囊菜单只展示前几个，多出来的不占内存。 */
    const val MAX_ACTIONS_PER_NOTIFICATION = 3

    private const val MAX_NOTIFICATIONS = 64

    private val lock = Any()

    /** key → (动作下标 → 注册项)；LinkedHashMap 按访问顺序淘汰。 */
    private val entries = LinkedHashMap<String, List<Registered>>(16, 0.75f, true)

    /** 一个可发送的通知动作。 */
    data class Registered(
        val title: String,
        val pendingIntent: PendingIntent,
        val remoteInputs: List<RemoteInput>,
    ) {
        val hasRemoteInput: Boolean get() = remoteInputs.isNotEmpty()
    }

    fun remember(key: String?, actions: Array<Notification.Action>?) {
        if (key.isNullOrEmpty()) return
        val registered = actions.orEmpty()
            .take(MAX_ACTIONS_PER_NOTIFICATION)
            .map { action ->
                Registered(
                    title = action.title?.toString().orEmpty(),
                    pendingIntent = action.actionIntent,
                    remoteInputs = action.remoteInputs?.toList().orEmpty(),
                )
            }
        synchronized(lock) {
            entries[key] = registered
            while (entries.size > MAX_NOTIFICATIONS) {
                entries.remove(entries.keys.first())
            }
        }
    }

    fun get(key: String?, index: Int): Registered? {
        if (key.isNullOrEmpty()) return null
        return synchronized(lock) { entries[key]?.getOrNull(index) }
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}
